package com.nextqubit.nexiris.reels

/**
 * Simple on-device keyword classifiers. No network, no ML model: good enough to see
 * what dominates your feed, and easy to extend. Keywords are matched against
 * lower-cased caption + hashtags + creator (English and common Hinglish terms).
 */
object TopicClassifier {

    const val OTHER = "Other"

    /** All topics, for "teach it" pickers. */
    val names: List<String> by lazy { topics.map { it.first } }

    /** Hashtags that say nothing about the content; hidden from stats and ignored for topics. */
    val genericHashtags = setOf(
        "#shorts", "#short", "#viral", "#viralvideo", "#viralreels", "#reels", "#reel", "#reelsinstagram",
        "#instagram", "#instagood", "#fyp", "#foryou", "#foryoupage", "#explore", "#explorepage",
        "#trending", "#trend", "#youtube", "#youtubeshorts", "#ytshorts", "#feed", "#instareels",
        "#reelitfeelit", "#love", "#like", "#follow", "#likeforlikes", "#followforfollowback",
    )

    private val topics: List<Pair<String, List<String>>> = listOf(
        "Comedy & memes" to listOf(
            "funniest", "hilarious", "sarcasm", "😆", "😹", "related to everyone", "मज़ाक", "कॉमेडी",
            "funny", "comedy", "meme", "memes", "lol", "lmao", "prank", "jokes", "joke", "relatable",
            "😂", "🤣", "comedyreels", "standup", "roast", "mazak", "bakchodi",
        ),
        "Cricket & sports" to listOf(
            "🏏", "⚽", "क्रिकेट",
            "cricket", "ipl", "virat", "kohli", "dhoni", "rohit", "worldcup", "t20", "football",
            "messi", "ronaldo", "fifa", "nba", "sports", "match", "wicket", "goal", "kabaddi",
        ),
        "Cars & bikes" to listOf(
            "rider", "riding", "moto", "biker", "biking", "touring", "helmet", "🏍", "🚗", "thar", "scorpio", "fortuner", "bmw", "audi", "porsche", "ferrari", "lamborghini", "harley", "yamaha", "pulsar", "splendor", "activa", "tesla", "बाइक", "गाड़ी",
            "car", "cars", "bike", "bikes", "motorcycle", "ride", "rider", "royalenfield",
            "himalayan", "ktm", "superbike", "supercar", "automobile", "modified", "exhaust", "drift",
        ),
        "Food" to listOf(
            "chai", "momos", "paneer", "maggi", "pizza", "burger", "खाना", "रेसिपी",
            "food", "recipe", "cooking", "foodie", "streetfood", "biryani", "restaurant", "chef",
            "dough", "bake", "baking", "cake", "kitchen", "rasoi",
            "khana", "tasty", "dessert", "cafe", "foodblogger",
        ),
        "Fitness & health" to listOf(
            "fit", "fitfam", "gains", "abs", "whey", "creatine", "supplement", "💪",
            "gym", "fitness", "workout", "bodybuilding", "diet", "protein", "yoga", "fatloss",
            "muscle", "health", "running", "calisthenics",
        ),
        "Tech & gadgets" to listOf(
            "chatbot", "gpt", "llm", "software", "python", "pyspark", "sql", "data", "analytics", "cloud", "aws",
            "tech", "iphone", "android", "smartphone", "gadget", "laptop", "ai", "coding",
            "programming", "developer", "unboxing", "samsung", "pixel", "chatgpt",
        ),
        "Money & business" to listOf(
            "economics", "ledger", "accounting", "tax", "gst", "salary", "income", "wealth", "economy", "₹", "$",
            "stock", "stocks", "trading", "invest", "investing", "sharemarket", "nifty", "sensex",
            "crypto", "bitcoin", "money", "finance", "business", "startup", "entrepreneur",
            "mutualfund", "sip", "passiveincome",
        ),
        "Music & dance" to listOf(
            "edit", "edits", "lyrics", "lyrical", "singer", "गाना", "गीत",
            "music", "song", "singing", "cover", "dance", "dancer", "rap", "remix", "guitar",
            "lofi", "bollywoodsongs", "choreography",
        ),
        "Movies & TV" to listOf(
            "cine", "cinema", "scenes", "climax", "dialogue", "south movie", "फिल्म",
            "movie", "movies", "film", "bollywood", "hollywood", "netflix", "series", "trailer",
            "actor", "actress", "scene", "webseries", "anime", "biggboss", "bigg", "salman", "srk",
            "shahrukh", "episode", "doomsday", "marvel", "ott", "kdrama",
        ),
        "News & politics" to listOf(
            "समाचार", "खबर",
            "news", "breaking", "politics", "election", "government", "modi", "parliament", "geopolitics", "war",
            "congress", "bjp", "debate",
        ),
        "Gaming" to listOf(
            "gaming", "gamer", "bgmi", "pubg", "freefire", "valorant", "minecraft", "gta",
            "esports", "gameplay", "ps5",
        ),
        "Travel & nature" to listOf(
            "pahad", "pahadi", "kumaoni", "garhwali", "uttarakhand", "himachal", "kashmir", "vlog", "vlogs", "amarnath", "yatra", "🏔", "⛰", "पहाड़",
            "travel", "trip", "mountains", "himalaya", "beach", "nature", "trek", "trekking",
            "wanderlust", "ladakh", "goa", "manali", "kedarnath", "rishikesh", "roadtrip", "backpacking",
        ),
        "Fashion & beauty" to listOf(
            "slim fit", "fragrance", "fragrances", "perfume", "attar", "wear", "pants", "boots", "shoes", "clothes", "clothing", "collection",
            "fashion", "outfit", "ootd", "style", "makeup", "skincare", "beauty", "hair",
            "saree", "streetwear", "grwm", "shirt", "pants", "shacket", "jacket", "sneakers", "kurta",
            "dress", "jeans", "menswear", "womenswear", "baddie", "styles", "wardrobe", "jacquard",
        ),
        "Learning & facts" to listOf(
            "jee", "neet", "maths", "math", "calculus", "chemistry", "biology", "interview", "placement", "career", "simplified", "तैयारी", "पढ़ाई", "परीक्षा", "इंटरव्यू",
            "facts", "knowledge", "education", "learn", "study", "science", "history", "upsc",
            "motivation", "tips", "didyouknow", "explained", "psychology", "space", "universe",
            "planet", "nasa", "galaxy", "physics", "betelgeuse", "geography", "revision", "mcq", "bpsc",
        ),
        "Pets & animals" to listOf(
            "🐾", "🐶", "🐱", "🐕", "🐈", "🐜", "stray", "bird", "birds", "wildlife", "ants", "insect", "snake", "elephant", "tiger", "lion",
            "dog", "dogs", "cat", "cats", "puppy", "kitten", "pet", "pets", "animal", "animals",
        ),
        "Shopping & deals" to listOf(
            "sale", "discount", "offer", "deal", "deals", "amazonfinds", "meesho", "flipkart",
            "unboxing", "haul", "budget", "cheap", "giveaway", "shopping", "% off",
        ),
        "Spiritual & astrology" to listOf(
            "god", "bhagwan", "mahakal", "shiv", "shiva", "hanuman", "darshan", "darsan", "kailash", "rehem", "allah", "waheguru", "🙏", "🕉", "🔱", "भगवान", "महादेव", "शिव", "राम",
            "tarot", "astrology", "zodiac", "horoscope", "mahadev", "krishna", "bhakti", "temple",
            "spiritual", "meditation", "manifest", "manifestation",
        ),
        "Life & family" to listOf(
            "maa", "mummy", "mumma", "papa", "father", "mother", "family", "middle class", "middleclass",
            "emotional", "heart touching", "hearttouching", "sister", "brother", "women", "patriarchy",
            "patriarchal", "society", "parents", "माँ", "मां", "पापा", "परिवार",
        ),
        "Relationships" to listOf(
            "love", "couple", "couplegoals", "relationship", "girlfriend", "boyfriend",
            "wedding", "breakup", "crush",
        ),
    )

    /** Audio lines that name no real song. */
    private val unnamedAudio = listOf("original audio", "original sound", "मूल ऑडियो")

    /**
     * Short keywords (≤3 chars, like "ai" or "ipl") must match a whole word; longer ones
     * may start a word, so "cricket" also matches "#cricketlovers". Emoji match anywhere.
     * Words are letters, digits and combining marks, so Hindi vowel signs stay inside a word.
     *
     * [creator] adds a second look at the handle: a keyword of 5+ letters anywhere inside it
     * counts three times ("eklavyaastrology" → astrology, "parasrider" → rider).
     * [audio]: when nothing else matches, a named song is used as text, and a reel that is just
     * a song with little or no caption counts as music.
     */
    fun classify(text: String, creator: String? = null, audio: String? = null): String {
        val byText = best(text, creator)
        if (byText != OTHER) return byText
        val song = audio?.trim()?.takeIf { a -> a.isNotEmpty() && unnamedAudio.none { a.lowercase().contains(it) } }
            ?: return OTHER
        val bySong = best(song, null)
        if (bySong != OTHER) return bySong
        val captionLetters = text.replace(creator ?: "", "").count { it.isLetter() }
        return if (captionLetters < 20) MUSIC else OTHER
    }

    private const val MUSIC = "Music & dance"

    private fun best(text: String, creator: String?): String {
        if (text.isBlank() && creator.isNullOrBlank()) return OTHER
        val haystack = text.lowercase().split(Regex("\\s+")).filterNot { it in genericHashtags }.joinToString(" ")
        val tokens = haystack.split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
        val handle = creator?.lowercase()?.filter { it.isLetter() }.orEmpty()
        val hashtags = haystack.split(' ').filter { it.startsWith("#") }.map { tag -> tag.filter { it.isLetter() } }

        fun matches(kw: String): Boolean = when {
            kw.any { !it.isLetterOrDigit() && Character.getType(it) != Character.NON_SPACING_MARK.toInt() &&
                Character.getType(it) != Character.COMBINING_SPACING_MARK.toInt() } -> haystack.contains(kw)
            kw.length <= 3 -> tokens.any { it == kw }
            else -> tokens.any { it.startsWith(kw) }
        }
        fun inHandle(kw: String): Boolean = kw.length >= 5 && kw.all { it.isLetter() } && handle.contains(kw)
        // Inside a hashtag, past its start: "#guarddogs" has no prefix match for "guard", but "#mypahadlife" has "pahad".
        fun midHashtag(kw: String): Boolean =
            kw.length >= 5 && kw.all { it.isLetter() } && hashtags.any { it.contains(kw) && !it.startsWith(kw) }

        var best = OTHER
        var bestScore = 0
        for ((topic, keywords) in topics) {
            val score = keywords.sumOf { kw -> (if (matches(kw) || midHashtag(kw)) 1 else 0) + (if (inHandle(kw)) 3 else 0) }
            if (score > bestScore) {
                bestScore = score
                best = topic
            }
        }
        return best
    }
}

object AdClassifier {

    const val BOOSTED_POST = "Boosted post"

    /**
     * Call-to-action button texts seen on Reels/Shorts ads, mapped to the ad's goal. Names are
     * chosen so they don't read like content topics ("Buy / shop", not "Shopping").
     */
    private val ctaFormats: List<Pair<String, List<String>>> = listOf(
        "Install app" to listOf("install", "install now", "download", "get app", "play game", "play now", "use app"),
        "Buy / shop" to listOf("shop now", "buy now", "order now", "get offer", "see menu", "view products", "shop"),
        "Sign up / lead" to listOf(
            "sign up", "apply now", "get quote", "book now", "contact us", "send message",
            "call now", "subscribe", "register", "get started", "whatsapp", "i'm interested", "i’m interested",
        ),
        "Learn more" to listOf("learn more", "visit site", "watch more", "see more", "open", "visit website"),
    )

    val knownCtas: Set<String> = ctaFormats.flatMap { it.second }.toSet()

    /** No button usually means a boosted post rather than a purpose-built ad. */
    fun formatFor(cta: String?): String {
        val c = cta?.lowercase()?.trim() ?: return BOOSTED_POST
        return ctaFormats.firstOrNull { (_, list) -> list.any { c == it || c.startsWith(it) } }?.first ?: BOOSTED_POST
    }

    /** What the ad is selling. Finance gets its own bucket because loan/trading ads are so common. */
    fun categoryFor(text: String): String {
        val t = text.lowercase()
        val finance = listOf(
            "loan", "credit card", "emi", "trading", "demat", "invest", "insurance", "upi",
            "cashback", "mutual fund", "interest", "stock", "crypto",
        )
        if (finance.any { t.contains(it) }) return "Finance & loans"
        val topic = TopicClassifier.classify(text)
        return if (topic == TopicClassifier.OTHER) "General" else topic
    }
}
