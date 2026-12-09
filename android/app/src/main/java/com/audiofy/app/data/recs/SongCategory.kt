package com.audiofy.app.data.recs

import com.audiofy.app.data.search.TextMatch

/** The kinds of music Explore keeps apart, so Hindi, English and Phonk never share a row. */
enum class SongCategory(val label: String) {
    HINDI("Hindi"),
    PUNJABI("Punjabi"),
    SOUTH("South Indian"),
    PHONK("Phonk"),
    KPOP("K-pop"),
    JAPANESE("Japanese"),
    ENGLISH("English"),
    /** Can't tell (yet): takes the category of the song or search it came from. */
    OTHER("More");

    /** Searches that bring fresh songs of this kind (rotated on every refresh). */
    val searches: List<String>
        get() = when (this) {
            HINDI -> listOf("latest hindi songs", "new bollywood songs", "hindi romantic songs", "bollywood hits", "hindi sad songs", "bollywood party songs")
            PUNJABI -> listOf("new punjabi songs", "punjabi hits", "punjabi romantic songs", "latest punjabi songs")
            SOUTH -> listOf("new tamil songs", "telugu hits", "tamil hits", "malayalam songs")
            PHONK -> listOf("phonk", "drift phonk", "brazilian phonk", "gym phonk", "aggressive phonk")
            KPOP -> listOf("kpop hits", "new kpop songs", "kpop songs")
            JAPANESE -> listOf("anime songs", "jpop hits", "japanese songs")
            ENGLISH -> listOf("top english songs", "new pop songs", "english hits", "english chill songs", "new english songs")
            OTHER -> emptyList()
        }
}

/** [strong]: clear evidence (script, known artist, label, keyword, words). Weak guesses defer to context. */
data class CategoryGuess(val category: SongCategory, val strong: Boolean)

/**
 * Guesses a song's language / kind from its title and artist, on the phone, with no network:
 * script (Devanagari → Hindi, Hangul → K-pop …), known artists and record labels, film-song patterns
 * ("(From "Movie")"), common Hindi / Punjabi words written in English letters, artists whose language
 * Audiofy has already learned ([learned]), and finally clear English words. When nothing is clear it
 * says so (weak [SongCategory.OTHER]) instead of guessing English, so the song takes the language of
 * the song or search it came from.
 */
object SongCategories {

    /**
     * Artist key → language learned from songs seen before ([ArtistLanguageLearner]); installed at startup.
     * Unit tests set and reset it.
     */
    @Volatile
    var learned: Map<String, SongCategory> = emptyMap()

    private val FEAT = Regex("""\b(?:feat\.?|ft\.?|featuring)\s+([^()\[\]|]+)""", RegexOption.IGNORE_CASE)
    private val FILM_SONG = Regex(
        """\(\s*from\s+["“'][^)]*\)|\bfrom\s+["“][^"”]+["”]|\blyrical\b|\bfull\s+(?:video\s+)?song\b|\bvideo\s+song\b|\bfull\s+audio\b|\baudio\s+jukebox\b""",
        RegexOption.IGNORE_CASE
    )
    private val JAPANESE_TITLE = Regex("""\btv\s*size\b|\banime\b|\bj-?pop\b|\b(?:opening|ending)\s+\d+\b""", RegexOption.IGNORE_CASE)

    /** [useLearned]: also use the artists learned so far (off when learning, so a guess never teaches itself). */
    fun classify(title: String, artist: String, useLearned: Boolean = true): CategoryGuess {
        val text = "$title $artist"
        val lower = text.lowercase()
        // Artists credited in the title count too ("Heeriye (feat. Arijit Singh)")
        val artistKeys = RecKeys.artistKeys(artist) + FEAT.findAll(title).flatMap { RecKeys.artistKeys(it.groupValues[1]) }
        val channel = TextMatch.normalize(artist)

        // Phonk first: "Hindi phonk" remixes belong with phonk
        if (PHONK_WORDS.any { it in lower } || artistKeys.any { it in PHONK_ARTISTS }) return strong(SongCategory.PHONK)

        scriptOf(text)?.let { return strong(it) }

        if (artistKeys.any { it in PUNJABI_ARTISTS }) return strong(SongCategory.PUNJABI)
        if (artistKeys.any { it in SOUTH_ARTISTS }) return strong(SongCategory.SOUTH)
        if (artistKeys.any { it in KPOP_ARTISTS }) return strong(SongCategory.KPOP)
        if (artistKeys.any { it in JAPANESE_ARTISTS }) return strong(SongCategory.JAPANESE)
        if (artistKeys.any { it in HINDI_ARTISTS }) return strong(SongCategory.HINDI)
        if (artistKeys.any { it in INTERNATIONAL_ARTISTS }) return strong(SongCategory.ENGLISH)

        // Record labels and their channels ("T-Series", "Speed Records", "HYBE LABELS" …)
        if (PUNJABI_LABELS.any { it in channel } || "punjabi" in lower) return strong(SongCategory.PUNJABI)
        if (SOUTH_LABELS.any { it in channel } || SOUTH_WORDS.any { it in lower }) return strong(SongCategory.SOUTH)
        if (KPOP_LABELS.any { it in channel } || "k-pop" in lower || "kpop" in lower) return strong(SongCategory.KPOP)
        if (JAPANESE_LABELS.any { it in channel } || JAPANESE_TITLE.containsMatchIn(title)) return strong(SongCategory.JAPANESE)
        if (HINDI_LABELS.any { it in channel } || HINDI_KEYWORDS.containsMatchIn(lower)) return strong(SongCategory.HINDI)

        val words = TextMatch.normalize(title).split(' ').filter { it.isNotEmpty() }
        val punjabi = words.count { it in PUNJABI_WORDS }
        // Each word counts once: "Na Na Na" is not three Hindi words
        val hindi = words.toSet().fold(0) { acc, w -> acc + if (w in HINDI_STRONG) 2 else if (w in HINDI_WEAK) 1 else 0 }
        // Words only Punjabi uses ("mainu", "kudi") outweigh words both languages share ("tera", "pyaar")
        if (punjabi >= 1 && punjabi * 4 >= hindi) return strong(SongCategory.PUNJABI)
        if (hindi >= 2) return strong(SongCategory.HINDI)

        // An Indian film / label upload ("(From "Animal")", "Lyrical", "Full Video Song")
        if (FILM_SONG.containsMatchIn(title)) return strong(SongCategory.HINDI)

        // An artist whose songs Audiofy has seen before
        if (useLearned) artistKeys.firstNotNullOfOrNull { learned[it] }?.let { return strong(it) }

        // English needs real English words, not just one "love" in a Hindi title
        val english = words.count { it in ENGLISH_WORDS }
        if (hindi == 0 && (english >= 2 || (english == 1 && words.size <= 2))) return strong(SongCategory.ENGLISH)
        return weak(SongCategory.OTHER)
    }

    /** A clear guess wins; otherwise the song takes the category it was suggested from. */
    fun resolve(title: String, artist: String, context: SongCategory?): SongCategory {
        val g = classify(title, artist)
        return if (g.strong || context == null) g.category else context
    }

    private fun strong(c: SongCategory) = CategoryGuess(c, true)
    private fun weak(c: SongCategory) = CategoryGuess(c, false)

    private fun scriptOf(text: String): SongCategory? {
        var kana = false
        for (ch in text) {
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.GURMUKHI -> return SongCategory.PUNJABI
                Character.UnicodeBlock.DEVANAGARI -> return SongCategory.HINDI
                Character.UnicodeBlock.TAMIL, Character.UnicodeBlock.TELUGU,
                Character.UnicodeBlock.KANNADA, Character.UnicodeBlock.MALAYALAM -> return SongCategory.SOUTH
                Character.UnicodeBlock.HANGUL_SYLLABLES, Character.UnicodeBlock.HANGUL_JAMO,
                Character.UnicodeBlock.HANGUL_COMPATIBILITY_JAMO -> return SongCategory.KPOP
                Character.UnicodeBlock.HIRAGANA, Character.UnicodeBlock.KATAKANA -> kana = true
                else -> Unit
            }
        }
        return if (kana) SongCategory.JAPANESE else null
    }

    private fun keys(vararg names: String): Set<String> = names.mapTo(HashSet()) { TextMatch.normalize(it) }

    /**
     * Artist names as the lookup sees them: the main artist key ("AC/DC" → "ac", "Tyler, The Creator" →
     * "tyler", "Lil Nas X" → "lil nas"), since [RecKeys.artistKeys] splits names on "/", ",", "x" and "&".
     */
    private fun artists(vararg names: String): Set<String> =
        names.mapTo(HashSet()) { RecKeys.artistKeys(it).firstOrNull() ?: TextMatch.normalize(it) }

    private val PHONK_WORDS = listOf("phonk", "montagem", "brazilian funk", "funk do ", "drift funk")

    private val PHONK_ARTISTS = artists(
        "Kordhell", "DVRST", "INTERWORLD", "MoonDeity", "Pharmacist", "KSLV Noh", "Ghostface Playa", "Hensonn",
        "PlayaPhonk", "LXNGVX", "Sxmpra", "Kaito Shoma", "NCTS", "Scythermane", "Freddie Dredd", "DJ Smokey",
        "Soudiere", "Haarper", "Narvent", "GRAVEDGR", "SAY3AM", "Murkoff", "Lxst Cxntury", "MXZI", "Dj FKU",
        "NUEKI", "TOLCHONOV", "ONIMXRU", "Shadxwbxrn", "Phonkha", "Dxrk", "Isolate.exe", "MUPP", "Ariis",
        "Slowboy", "S3BZS", "XANTESHA", "Mc Orsen", "Hxnryy"
    )

    private val PUNJABI_ARTISTS = artists(
        "Diljit Dosanjh", "AP Dhillon", "Karan Aujla", "Sidhu Moose Wala", "Shubh", "Guru Randhawa", "Gurnam Bhullar",
        "Ammy Virk", "Jass Manak", "Harrdy Sandhu", "Babbu Maan", "Garry Sandhu", "Arjan Dhillon", "Amrit Maan",
        "Sukh-E", "Jassa Dhillon", "Gur Sidhu", "Tegi Pannu", "Prem Dhillon", "R Nait", "Parmish Verma",
        "Sunanda Sharma", "Nimrat Khaira", "Afsana Khan", "Jasmine Sandlas", "Mankirt Aulakh", "Kaka",
        "Satinder Sartaaj", "Gippy Grewal", "Jordan Sandhu", "Veer Sandhu", "Cheema Y", "Navaan Sandhu",
        "Imran Khan", "Jazzy B", "Sukhbir", "Gurdas Maan", "Hustinder", "Bohemia", "Yo Yo Honey Singh",
        "Sippy Gill", "Dilpreet Dhillon", "Rajvir Jawanda", "Nirvair Pannu", "Shinda Kahlon", "Gurinder Gill",
        "Shinda Grewal", "Harnoor", "Nijjar", "Sabi Bhinder", "Jasmeen Akhtar", "Gulab Sidhu", "Kulwinder Billa",
        "Mehtab Virk", "Hardy Sandhu", "Jaz Dhami", "Raf-Saperra", "Dhanda Nyoliwala", "Kanwar Grewal",
        "Barbie Maan", "Gurlez Akhtar", "Simar Kaur", "Yuvraj Hans", "Ranjit Bawa", "Maninder Buttar",
        "Jass Bajwa", "Sharry Mann", "Amrinder Gill", "Kamal Khan", "Bilal Saeed", "Arjan Dhillon"
    )

    private val HINDI_ARTISTS = artists(
        "Arijit Singh", "Shreya Ghoshal", "Pritam", "Atif Aslam", "Jubin Nautiyal", "Neha Kakkar", "Vishal Mishra",
        "KK", "Sonu Nigam", "A.R. Rahman", "A R Rahman", "Darshan Raval", "Armaan Malik", "Sachet Tandon",
        "Parampara Tandon", "Sachet-Parampara", "Anuv Jain", "Lata Mangeshkar", "Kishore Kumar", "Mohammed Rafi",
        "Asha Bhosle", "Udit Narayan", "Alka Yagnik", "Kumar Sanu", "Shaan", "Mohit Chauhan", "Sunidhi Chauhan",
        "Shankar Mahadevan", "Vishal-Shekhar", "Amit Trivedi", "Badshah", "Raftaar", "DIVINE", "Emiway Bantai",
        "King", "MC Stan", "Seedhe Maut", "KR\$NA", "Asees Kaur", "Tulsi Kumar", "Palak Muchhal",
        "Dhvani Bhanushali", "Javed Ali", "Rahat Fateh Ali Khan", "Nusrat Fateh Ali Khan", "Ankit Tiwari",
        "Mithoon", "Tanishk Bagchi", "Sachin-Jigar", "Shilpa Rao", "Jonita Gandhi", "Monali Thakur", "Papon",
        "Amaal Mallik", "Stebin Ben", "Raghav Chaitanya", "Lucky Ali", "Kailash Kher", "Sukhwinder Singh",
        "Mika Singh", "Benny Dayal", "Neeti Mohan", "Harshdeep Kaur", "Vishal Dadlani", "Salim-Sulaiman",
        "Ajay-Atul", "Anu Malik", "Himesh Reshammiya", "Jagjit Singh", "Faheem Abdullah", "Aditya Rikhari",
        "B Praak", "Arko", "Payal Dev", "Jasleen Royal", "Yasser Desai", "Shashwat Sachdev", "Ritviz",
        "Shankar Ehsaan Loy", "Mohd Danish", "Altamash Faridi", "Abhijeet", "Sanam", "Rochak Kohli", "Sajid-Wajid",
        "Rekha Bhardwaj", "Kavita Krishnamurthy", "Hariharan", "Akhil Sachdeva", "Nikhita Gandhi",
        "Mohammed Irfan", "Pawan Singh", "Khesari Lal Yadav",
        // more Bollywood, indie and Hindi rap
        "Sachin Jigar", "Vishal Shekhar", "Shekhar Ravjiani", "Kumaar", "Irshad Kamil", "Amitabh Bhattacharya",
        "Sharib Toshi", "Arjun Kanungo", "Akull", "Jaani", "Asim Azhar", "Ali Zafar", "Shae Gill", "Abdul Hannan",
        "Hasan Raheem", "Talha Anjum", "Talhah Yunus", "Young Stunners", "Kaifi Khalil", "Arpit Bala",
        "Prateek Kuhad", "Lost Stories", "Nucleya", "Hanumankind", "Paradox", "Dino James", "Ikka", "Naezy",
        "Sona Mohapatra", "Shalmali Kholgade", "Sukriti Kakar", "Prakriti Kakar", "Tony Kakkar", "Sonu Kakkar",
        "Mamta Sharma", "Antara Mitra", "Dev Negi", "Nakash Aziz", "Divya Kumar", "Mame Khan", "Anupam Roy",
        "Ash King", "Clinton Cerejo", "Vishal Bhardwaj", "Sneha Khanwalkar", "Ram Sampath", "Shantanu Moitra",
        "Hans Raj Hans", "Sabri Brothers", "Abida Parveen", "Ghulam Ali", "Mehdi Hassan", "Pankaj Udhas",
        "Anup Jalota", "Bombay Vikings", "Euphoria", "Indian Ocean", "The Local Train", "When Chai Met Toast",
        "Lifafa", "Osho Jain", "Kaavish", "Bayaan", "Mitraz", "Vilen", "Dhanji", "Kaam Bhaari", "Bharg",
        "Tsumyoki", "Yashraj", "Manoj Muntashir", "Rashmi Virag", "Kunaal Vermaa", "Neha Bhasin", "Akasa",
        "Zaeden", "Samar Mehdi", "Raj Barman", "Rahul Jain", "Gajendra Verma", "Amit Mishra", "Lisa Mishra",
        "Aastha Gill", "Pav Dharia", "Jasbir Jassi", "Daler Mehndi", "Mohammed Aziz", "Bappi Lahiri",
        "R.D. Burman", "R D Burman", "S.D. Burman", "Kalyanji-Anandji", "Laxmikant-Pyarelal", "Nadeem-Shravan",
        "Jatin-Lalit", "Kavita Seth", "Sachet Parampara"
    )

    private val SOUTH_ARTISTS = artists(
        "Anirudh Ravichander", "Sid Sriram", "Yuvan Shankar Raja", "Devi Sri Prasad", "Thaman S", "S. Thaman",
        "S. P. Balasubrahmanyam", "Ilaiyaraaja", "Harris Jayaraj", "G. V. Prakash", "Hiphop Tamizha",
        "Santhosh Narayanan", "Vijay Antony", "K. S. Chithra", "Sai Abhyankkar", "Mani Sharma", "M. M. Keeravani",
        "Haricharan", "Chinmayi", "Shweta Mohan", "Vineeth Sreenivasan", "Sushin Shyam", "Dabzee", "Arivu",
        "Jakes Bejoy", "Gopi Sundar", "Anirudh", "D. Imman", "D Imman", "Dhanush", "Sivakarthikeyan",
        "Hesham Abdul Wahab", "Justin Prabhakaran", "Sean Roldan", "Ghibran", "Leon James", "Govind Vasantha",
        "Kapil Kapilan", "Shakthisree Gopalan", "Mangli", "Rahul Sipligunj", "Ram Miriyala", "Anurag Kulkarni",
        "Vijay Yesudas", "K. J. Yesudas", "Ajaneesh Loknath", "Arjun Janya", "V. Harikrishna", "Ravi Basrur",
        "Charan Raj", "Vasuki Vaibhav", "Shaan Rahman", "Bijibal", "M. Jayachandran", "Rex Vijayan",
        "Vidyasagar", "Bheems Ceciroleo", "Sricharan Pakala", "Asal Kolaar", "Paal Dabba", "Ofro",
        "Therukural Arivu", "Andrea Jeremiah"
    )

    private val KPOP_ARTISTS = artists(
        "BTS", "BLACKPINK", "NewJeans", "Stray Kids", "TWICE", "SEVENTEEN", "aespa", "IVE", "LE SSERAFIM",
        "Jungkook", "Jung Kook", "Jimin", "JENNIE", "LISA", "ROSÉ", "EXO", "NCT 127", "NCT DREAM",
        "ENHYPEN", "TXT", "TOMORROW X TOGETHER", "ITZY", "Red Velvet", "(G)I-DLE", "ATEEZ", "BIGBANG",
        "IU", "Agust D", "SUGA", "j-hope", "ILLIT", "BABYMONSTER", "KISS OF LIFE", "ZEROBASEONE",
        "RIIZE", "BOYNEXTDOOR", "TREASURE", "MAMAMOO", "SHINee", "Taeyeon", "Girls' Generation", "PSY",
        "JISOO", "Taemin", "Baekhyun", "TAEYANG", "G-DRAGON", "NMIXX", "STAYC", "fromis_9", "Kep1er", "TWS",
        "PLAVE", "QWER", "DAY6", "WOODZ", "Zico", "Crush", "DEAN", "Heize", "Jay Park", "pH-1", "BIBI", "Sunmi",
        "HyunA", "CHUNG HA", "Hwasa", "Apink", "MONSTA X", "THE BOYZ", "XG", "VIVIZ", "KATSEYE", "MEOVV",
        "Hearts2Hearts", "izna", "NCT WISH", "NCT U", "WayV", "Lee Young Ji"
    )

    private val JAPANESE_ARTISTS = artists(
        "YOASOBI", "Ado", "LiSA", "Kenshi Yonezu", "Aimer", "Eve", "Official HIGE DANDism", "RADWIMPS", "King Gnu",
        "Fujii Kaze", "Vaundy", "Mrs. GREEN APPLE", "Mrs GREEN APPLE", "Yorushika", "Hikaru Utada", "Utada Hikaru",
        "ZUTOMAYO", "tuki.", "Ikimonogakari", "Aimyon", "back number", "Spitz", "Mr.Children", "ONE OK ROCK",
        "Creepy Nuts", "imase", "Tatsuya Kitani", "Natori", "Yuuri", "Ayase", "milet", "KANA-BOON",
        "ASIAN KUNG-FU GENERATION", "FLOW", "SPYAIR", "Linked Horizon", "Hiroyuki Sawano", "SawanoHiroyuki[nZk]",
        "Yoko Kanno", "Joe Hisaishi", "MAN WITH A MISSION", "Mili", "Reol", "Hoshimachi Suisei", "Mori Calliope",
        "Masayoshi Takanaka", "Tatsuro Yamashita", "Mariya Takeuchi", "Miki Matsubara", "Perfume", "BABYMETAL",
        "Atarashii Gakko!", "Novelbright", "Saucy Dog", "Tani Yuuki", "Ryokuoushoku Shakai", "Hitorie",
        "Aqua Timez", "UVERworld", "L'Arc~en~Ciel", "supercell", "Kalafina", "ClariS", "Eir Aoi", "MAO ABE",
        "TK from Ling tosite sigure"
    )

    /** Big English / Western / Latin acts: their songs are clearly "International". */
    private val INTERNATIONAL_ARTISTS = artists(
        "Taylor Swift", "The Weeknd", "Ed Sheeran", "Billie Eilish", "Dua Lipa", "Justin Bieber", "Ariana Grande",
        "Bruno Mars", "Coldplay", "Olivia Rodrigo", "Post Malone", "Sabrina Carpenter", "Drake", "Kendrick Lamar",
        "Travis Scott", "Eminem", "J. Cole", "Future", "21 Savage", "Kanye West", "Rihanna", "Beyonce", "Beyoncé",
        "Lady Gaga", "Katy Perry", "Selena Gomez", "Shawn Mendes", "Charlie Puth", "Harry Styles", "One Direction",
        "Imagine Dragons", "Maroon 5", "OneRepublic", "Linkin Park", "Queen", "The Beatles", "Michael Jackson",
        "Adele", "Sia", "Halsey", "Lana Del Rey", "SZA", "Doja Cat", "Nicki Minaj", "Cardi B", "Megan Thee Stallion",
        "Lil Nas X", "Lil Baby", "Lil Uzi Vert", "Juice WRLD", "XXXTENTACION", "Lil Peep", "Mac Miller",
        "Tyler, The Creator", "Frank Ocean", "Daniel Caesar", "Joji", "Lauv", "Lewis Capaldi", "Sam Smith",
        "James Arthur", "Calvin Harris", "David Guetta", "Martin Garrix", "Marshmello", "Alan Walker", "Avicii",
        "Kygo", "The Chainsmokers", "Zedd", "Tiësto", "DJ Snake", "Major Lazer", "Diplo", "Swedish House Mafia",
        "Arctic Monkeys", "Tame Impala", "The Neighbourhood", "Cigarettes After Sex", "Mitski", "Clairo",
        "beabadoobee", "Conan Gray", "Gracie Abrams", "Chappell Roan", "Benson Boone", "Tate McRae", "Charli xcx",
        "Doechii", "Teddy Swims", "Hozier", "Noah Kahan", "Zach Bryan", "Morgan Wallen", "Luke Combs",
        "Chris Stapleton", "Bad Bunny", "J Balvin", "Daddy Yankee", "Shakira", "Karol G", "Ozuna", "Peso Pluma",
        "Rauw Alejandro", "Anitta", "Rosalía", "Pitbull", "Enrique Iglesias", "Luis Fonsi", "Camila Cabello",
        "Khalid", "Kehlani", "Jhené Aiko", "Chris Brown", "Usher", "Akon", "50 Cent", "Snoop Dogg", "Dr. Dre",
        "2Pac", "The Notorious B.I.G.", "Jay-Z", "Kid Cudi", "Childish Gambino", "Metro Boomin", "Playboi Carti",
        "Don Toliver", "Gunna", "Young Thug", "NF", "Jack Harlow", "Central Cee", "Stormzy", "Labrinth", "ZAYN",
        "Niall Horan", "Louis Tomlinson", "Miley Cyrus", "Demi Lovato", "Jonas Brothers", "Meghan Trainor",
        "Ava Max", "Bebe Rexha", "Rita Ora", "Ellie Goulding", "Florence + The Machine", "Glass Animals",
        "Twenty One Pilots", "Fall Out Boy", "Panic! At The Disco", "My Chemical Romance", "Green Day", "Nirvana",
        "Foo Fighters", "Red Hot Chili Peppers", "AC/DC", "Guns N' Roses", "Metallica", "Bon Jovi", "Eagles",
        "Fleetwood Mac", "Elton John", "ABBA", "Kavinsky", "Lorde", "Troye Sivan", "Ruth B.", "Passenger",
        "Vance Joy", "James Bay", "Dean Lewis", "Alec Benjamin", "Jeremy Zucker", "Powfu", "Rex Orange County",
        "Steve Lacy", "The Kid LAROI", "Ice Spice", "Lizzo", "Jason Derulo", "Flo Rida", "Sean Paul", "Bob Marley",
        "Gotye", "Natasha Bedingfield", "Kanye", "Lil Wayne", "Pharrell Williams", "Justin Timberlake",
        "Mark Ronson", "Harry Styles", "Sam Fender", "The Kooks", "The 1975", "Wiz Khalifa", "Pharrell"
    )

    private val SOUTH_WORDS = listOf("tamil", "telugu", "malayalam", "kannada", "kollywood", "tollywood", "mollywood", "sandalwood")

    /** Hindi / Bollywood record labels, matched on the channel only (a song called "Venus" isn't Hindi). */
    private val HINDI_LABELS = keys(
        "t-series", "tseries", "t series", "zee music", "tips official", "tips music", "yrf", "saregama",
        "sony music india", "times music", "venus records", "venus worldwide", "shemaroo", "eros now",
        "universal music india", "desi music factory", "vyrl originals", "jjust music"
    ).toList()

    /** Words that mark a Hindi upload, as whole words anywhere in title or channel. */
    private val HINDI_KEYWORDS = Regex("""\b(?:bollywood|hindi|bhojpuri|ghazal|qawwali)\b""")
    private val PUNJABI_LABELS = keys(
        "speed records", "white hill", "desi melodies", "geet mp3", "humble music", "sony music punjabi",
        "t series apna punjab", "jass records", "brown town music", "rehaan records"
    ).toList()
    private val SOUTH_LABELS = keys(
        "aditya music", "lahari music", "think music", "sun music", "sony music south", "saregama tamil",
        "saregama telugu", "saregama malayalam", "anand audio", "mango music", "tips tamil", "divo music",
        "muzik247", "goodwill entertainments", "zee music south"
    ).toList()
    private val KPOP_LABELS = keys(
        "hybe labels", "smtown", "jyp entertainment", "yg entertainment", "1thek", "stone music entertainment",
        "starshipttv", "cube entertainment", "kakao entertainment", "genie music", "mnet k pop", "big hit labels"
    ).toList()
    private val JAPANESE_LABELS = keys(
        "the first take", "avex", "sony music japan", "sonymusicjapan", "toho animation", "aniplex", "lantis",
        "king records", "victor entertainment", "pony canyon", "universal music japan", "warner music japan"
    ).toList()

    private val PUNJABI_WORDS = keys(
        "mainu", "tainu", "tenu", "kudi", "kudiyan", "munda", "jatt", "jatti", "yaariyan", "sohni", "sohneya",
        "sohniye", "pind", "gabru", "nakhre", "vich", "naal", "laara", "lagdi", "kardi", "sajjna", "mitran",
        "jattan", "munde", "patiala", "kithe", "ohdi", "jind", "mahiya", "gallan", "nakhra", "tera ni"
    )

    /** Words that alone make a title Hindi (counted twice). */
    private val HINDI_STRONG = keys(
        "dil", "pyaar", "pyar", "ishq", "mohabbat", "tera", "teri", "tere", "mera", "meri", "tujhe", "mujhe",
        "tujhse", "mujhse", "tujhko", "mujhko", "tum", "tumhe", "tumko", "humko", "kya", "kyun", "nahi", "nahin",
        "hai", "hain", "hoon", "jaana", "sanam", "yaara", "zindagi", "khuda", "rabba", "sajna", "saajan", "mahi",
        "maahi", "dhadkan", "naina", "baarish", "kahani", "safar", "judaa", "raatein", "chaand", "aankhein",
        "ankhein", "kabhi", "saath", "dard", "dooriyan", "lamhe", "aashiqui", "aashiq", "deewana", "deewani",
        "dilbar", "jaan", "jaane", "pehla", "pehli", "kesariya", "ranjha", "raabta", "apna", "apni", "sapne",
        "khwab", "khwaab", "bekhayali", "tadap", "mehfil", "duniya", "hua", "hui", "gaya", "gayi", "jaise",
        "phir", "abhi", "kuch", "koi", "yeh", "woh", "agar", "dekha", "kaho", "milna", "mile", "mila", "rahe",
        "raha", "rahi", "aur", "bana", "banke", "chali", "chalo", "jaun", "jaoon", "tujh", "humsafar", "ishqa",
        "sajde", "sajni", "humnava", "tumhari", "hamari", "bheegi", "barsaat", "pardesi", "yaadein", "jeena",
        "marna", "piya", "mitwa", "dholna", "channa", "mehbooba", "ishqiya", "saiyaan", "zara", "thoda",
        "aaja", "aayi", "aaye", "aaj", "raat", "chand", "nazar", "nazrein", "lamha", "heeriye", "raanjhan",
        "raanjhana", "jhoome", "jhumka", "satranga", "tauba", "chaleya", "malang", "hawayein", "galliyan",
        "khairiyat", "shayad", "kalank", "mehendi", "dulhan", "shaadi", "nachde", "ghungroo", "bairiya",
        "kabira", "sajan", "bulleya", "ilahi", "kaise", "kitni", "kitna", "tujhme", "kyunki", "hothon", "dhoop",
        "baatein", "musafir", "aawara", "awara", "humdard"
    )

    /** Hindi words that are also English words or names (need two of them). */
    private val HINDI_WEAK = keys("main", "tu", "mere", "hum", "na", "ho", "re", "ve", "maa", "rang", "mann", "pal", "chal", "ek", "kal", "tha", "thi", "sang")

    /** Clearly English words (short ones like "i", "in", "to" are left out: Hindi titles use them too). */
    private val ENGLISH_WORDS = keys(
        "the", "you", "your", "me", "my", "love", "baby", "girl", "boy", "heart", "night", "im", "dont",
        "cant", "we", "for", "with", "all", "never", "again", "tonight", "feel", "like", "know", "want",
        "need", "go", "come", "dance", "summer", "forever", "remember", "world", "life", "time", "die",
        "light", "lights", "eyes", "blue", "red", "home", "dream", "dreams", "kiss", "lonely", "alone",
        "hello", "goodbye", "sorry", "rain", "fire", "wild", "free", "stay", "what", "when", "where", "why",
        "who", "this", "that", "is", "are", "was", "be", "just", "only", "every", "everything", "nothing",
        "something", "always", "back", "down", "up", "out", "over", "into", "from", "think", "say", "tell",
        "talk", "walk", "run", "fall", "falling", "lose", "lost", "find", "found", "hold", "touch", "move",
        "better", "bad", "good", "sweet", "cold", "hot", "young", "old", "new", "last", "first", "girls",
        "boys", "people", "dancing", "lover", "friends", "midnight", "sky", "star", "stars", "moon", "ocean",
        "city", "road", "money", "party", "crazy", "happy", "sad", "kill", "angel", "devil", "heaven", "day",
        "days", "nights", "story", "blinding", "shape", "levitating", "flowers", "starboy", "perfect"
    )
}

/**
 * Learns which language each artist sings in, from songs Audiofy has already placed clearly
 * (pure, unit-tested; [RecommendationRepository] saves it). An artist counts as known once at least
 * [MIN_SONGS] different songs were seen and [MIN_SHARE] of them agree. Seeing a song again changes nothing.
 */
class ArtistLanguageLearner(initial: Map<String, Map<String, String>> = emptyMap()) {
    /** Artist key → (song title key → category name). */
    private val songs = HashMap<String, LinkedHashMap<String, String>>().apply {
        initial.forEach { (artist, bySong) -> put(artist, LinkedHashMap(bySong)) }
    }

    /** Counts this song for its artist when its language is clear from the song itself. True if anything changed. */
    @Synchronized
    fun observe(title: String, artist: String): Boolean {
        val key = RecKeys.primaryArtistKey(artist)
        if (key.isEmpty()) return false
        // Only evidence from the song itself, never from what was already learned about the artist
        val guess = SongCategories.classify(title, artist, useLearned = false)
        if (!guess.strong || guess.category == SongCategory.OTHER) return false
        val songKey = TextMatch.normalize(title).take(80)
        val bySong = songs.getOrPut(key) { LinkedHashMap() }
        if (bySong[songKey] == guess.category.name) return false
        bySong[songKey] = guess.category.name
        if (bySong.size > MAX_SONGS_PER_ARTIST) bySong.remove(bySong.keys.first())
        if (songs.size > MAX_ARTISTS) {
            // Forget the artists seen least
            songs.entries.sortedBy { it.value.size }.take(songs.size - MAX_ARTISTS).map { it.key }.forEach(songs::remove)
        }
        return true
    }

    /** Artist key → language, for artists with enough agreeing songs. */
    @Synchronized
    fun learned(): Map<String, SongCategory> = songs.mapNotNull { (artist, bySong) ->
        val counts = bySong.values.groupingBy { it }.eachCount()
        val (top, n) = counts.maxByOrNull { it.value } ?: return@mapNotNull null
        if (bySong.size >= MIN_SONGS && n.toDouble() / bySong.size >= MIN_SHARE) {
            runCatching { SongCategory.valueOf(top) }.getOrNull()?.let { artist to it }
        } else null
    }.toMap()

    @Synchronized
    fun snapshot(): Map<String, Map<String, String>> = songs.mapValues { LinkedHashMap(it.value) }

    companion object {
        const val MIN_SONGS = 3
        const val MIN_SHARE = 0.8
        const val MAX_ARTISTS = 3_000
        const val MAX_SONGS_PER_ARTIST = 20
    }
}
