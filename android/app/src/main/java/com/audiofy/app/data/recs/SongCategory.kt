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

/** [strong]: clear evidence (script, known artist, keyword, words). Weak guesses defer to context. */
data class CategoryGuess(val category: SongCategory, val strong: Boolean)

/**
 * Guesses a song's category from its title and artist, on the phone, with no network:
 * script (Devanagari → Hindi …), known artists, keywords ("phonk", "punjabi", "bollywood"),
 * and common Hindi / Punjabi words written in English letters ("Tum Hi Ho", "Mainu Tera").
 */
object SongCategories {

    fun classify(title: String, artist: String): CategoryGuess {
        val text = "$title $artist"
        val lower = text.lowercase()
        val artistKeys = RecKeys.artistKeys(artist)

        // Phonk first: "Hindi phonk" remixes belong with phonk
        if (PHONK_WORDS.any { it in lower } || artistKeys.any { it in PHONK_ARTISTS }) return strong(SongCategory.PHONK)

        scriptOf(text)?.let { return strong(it) }

        if (artistKeys.any { it in PUNJABI_ARTISTS }) return strong(SongCategory.PUNJABI)
        if (artistKeys.any { it in SOUTH_ARTISTS }) return strong(SongCategory.SOUTH)
        if (artistKeys.any { it in KPOP_ARTISTS }) return strong(SongCategory.KPOP)
        if (artistKeys.any { it in HINDI_ARTISTS }) return strong(SongCategory.HINDI)

        if ("punjabi" in lower) return strong(SongCategory.PUNJABI)
        if (SOUTH_WORDS.any { it in lower }) return strong(SongCategory.SOUTH)
        if (HINDI_LABELS.any { it in lower }) return strong(SongCategory.HINDI)
        if ("k-pop" in lower || "kpop" in lower) return strong(SongCategory.KPOP)
        if ("anime" in lower || "j-pop" in lower || "jpop" in lower) return strong(SongCategory.JAPANESE)

        val words = TextMatch.normalize(title).split(' ').filter { it.isNotEmpty() }
        val punjabi = words.count { it in PUNJABI_WORDS }
        val hindi = words.fold(0) { acc, w -> acc + if (w in HINDI_STRONG) 2 else if (w in HINDI_WEAK) 1 else 0 }
        // Words only Punjabi uses ("mainu", "kudi") outweigh words both languages share ("tera", "pyaar")
        if (punjabi >= 1 && punjabi * 4 >= hindi) return strong(SongCategory.PUNJABI)
        if (hindi >= 2) return strong(SongCategory.HINDI)

        val english = words.count { it in ENGLISH_WORDS }
        if (english >= 1 && hindi == 0) return strong(SongCategory.ENGLISH)
        return if (text.any { it in 'a'..'z' || it in 'A'..'Z' }) weak(SongCategory.ENGLISH) else weak(SongCategory.OTHER)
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

    private val PHONK_WORDS = listOf("phonk", "montagem", "brazilian funk", "funk do ", "drift funk")

    private val PHONK_ARTISTS = keys(
        "Kordhell", "DVRST", "INTERWORLD", "MoonDeity", "Pharmacist", "KSLV Noh", "Ghostface Playa", "Hensonn",
        "PlayaPhonk", "LXNGVX", "Sxmpra", "Kaito Shoma", "NCTS", "Scythermane", "Freddie Dredd", "DJ Smokey",
        "Soudiere", "Haarper", "Narvent", "GRAVEDGR", "SAY3AM", "Murkoff", "Lxst Cxntury", "MXZI", "Dj FKU",
        "NUEKI", "TOLCHONOV", "ONIMXRU", "Shadxwbxrn", "Phonkha", "Dxrk", "Isolate.exe", "MUPP", "Ariis",
        "Slowboy", "S3BZS", "XANTESHA", "Mc Orsen", "Hxnryy"
    )

    private val PUNJABI_ARTISTS = keys(
        "Diljit Dosanjh", "AP Dhillon", "Karan Aujla", "Sidhu Moose Wala", "Shubh", "Guru Randhawa", "Gurnam Bhullar",
        "Ammy Virk", "Jass Manak", "Harrdy Sandhu", "Babbu Maan", "Garry Sandhu", "Arjan Dhillon", "Amrit Maan",
        "Sukh-E", "Jassa Dhillon", "Gur Sidhu", "Tegi Pannu", "Prem Dhillon", "R Nait", "Parmish Verma",
        "Sunanda Sharma", "Nimrat Khaira", "Afsana Khan", "Jasmine Sandlas", "Mankirt Aulakh", "Kaka",
        "Satinder Sartaaj", "Gippy Grewal", "Jordan Sandhu", "Veer Sandhu", "Cheema Y", "Navaan Sandhu",
        "Imran Khan", "Jazzy B", "Sukhbir", "Gurdas Maan", "Hustinder", "Bohemia", "Yo Yo Honey Singh",
        "Sippy Gill", "Dilpreet Dhillon", "Rajvir Jawanda", "Nirvair Pannu", "Shinda Kahlon"
    )

    private val HINDI_ARTISTS = keys(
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
        "Mohammed Irfan", "Pawan Singh", "Khesari Lal Yadav"
    )

    private val SOUTH_ARTISTS = keys(
        "Anirudh Ravichander", "Sid Sriram", "Yuvan Shankar Raja", "Devi Sri Prasad", "Thaman S", "S. Thaman",
        "S. P. Balasubrahmanyam", "Ilaiyaraaja", "Harris Jayaraj", "G. V. Prakash", "Hiphop Tamizha",
        "Santhosh Narayanan", "Vijay Antony", "K. S. Chithra", "Sai Abhyankkar", "Mani Sharma", "M. M. Keeravani",
        "Haricharan", "Chinmayi", "Shweta Mohan", "Vineeth Sreenivasan", "Sushin Shyam", "Dabzee", "Arivu",
        "Jakes Bejoy", "Gopi Sundar"
    )

    private val KPOP_ARTISTS = keys(
        "BTS", "BLACKPINK", "NewJeans", "Stray Kids", "TWICE", "SEVENTEEN", "aespa", "IVE", "LE SSERAFIM",
        "Jungkook", "Jung Kook", "Jimin", "JENNIE", "LISA", "ROSÉ", "EXO", "NCT 127", "NCT DREAM",
        "ENHYPEN", "TXT", "TOMORROW X TOGETHER", "ITZY", "Red Velvet", "(G)I-DLE", "ATEEZ", "BIGBANG",
        "IU", "Agust D", "SUGA", "j-hope", "ILLIT", "BABYMONSTER", "KISS OF LIFE", "ZEROBASEONE",
        "RIIZE", "BOYNEXTDOOR", "TREASURE", "MAMAMOO", "SHINee", "Taeyeon", "Girls' Generation", "PSY"
    )

    private val SOUTH_WORDS = listOf("tamil", "telugu", "malayalam", "kannada", "kollywood", "tollywood", "mollywood")

    private val HINDI_LABELS = listOf(
        "bollywood", "hindi", "t-series", "tseries", "zee music", "tips official", "yrf", "saregama",
        "sony music india", "bhojpuri", "ghazal", "qawwali", "sufi"
    )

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
        "aaja", "aayi", "aaye", "aaj", "raat", "chand", "nazar", "nazrein", "lamha"
    )

    /** Hindi words that are also English words or names (need two of them). */
    private val HINDI_WEAK = keys("main", "tu", "mere", "hum", "na", "ho", "re", "ve", "maa", "rang", "mann", "sun", "pal", "chal", "ek", "kal", "tha", "thi", "sang")

    private val ENGLISH_WORDS = keys(
        "the", "you", "your", "me", "my", "love", "baby", "girl", "boy", "heart", "night", "i", "im", "dont",
        "cant", "we", "it", "of", "and", "to", "in", "on", "for", "with", "all", "never", "again", "tonight",
        "feel", "like", "know", "want", "need", "go", "come", "dance", "summer", "forever", "remember",
        "world", "life", "time", "die", "light", "lights", "eyes", "blue", "red", "home", "dream", "dreams",
        "kiss", "lonely", "alone", "hello", "goodbye", "sorry", "rain", "fire", "wild", "free", "stay"
    )
}
