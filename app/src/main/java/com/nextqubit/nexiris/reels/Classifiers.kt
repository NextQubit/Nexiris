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
            "funny", "comedy", "meme", "memes", "lol", "lmao", "prank", "jokes", "joke", "relatable",
            "😂", "🤣", "comedyreels", "standup", "roast", "mazak", "bakchodi",
        ),
        "Cricket & sports" to listOf(
            "cricket", "ipl", "virat", "kohli", "dhoni", "rohit", "worldcup", "t20", "football",
            "messi", "ronaldo", "fifa", "nba", "sports", "match", "wicket", "goal", "kabaddi",
        ),
        "Cars & bikes" to listOf(
            "car", "cars", "bike", "bikes", "motorcycle", "ride", "rider", "royalenfield",
            "himalayan", "ktm", "superbike", "supercar", "automobile", "modified", "exhaust", "drift",
        ),
        "Food" to listOf(
            "food", "recipe", "cooking", "foodie", "streetfood", "biryani", "restaurant", "chef",
            "dough", "bake", "baking", "cake", "kitchen", "rasoi",
            "khana", "tasty", "dessert", "cafe", "foodblogger",
        ),
        "Fitness & health" to listOf(
            "gym", "fitness", "workout", "bodybuilding", "diet", "protein", "yoga", "fatloss",
            "muscle", "health", "running", "calisthenics",
        ),
        "Tech & gadgets" to listOf(
            "tech", "iphone", "android", "smartphone", "gadget", "laptop", "ai", "coding",
            "programming", "developer", "unboxing", "samsung", "pixel", "chatgpt",
        ),
        "Money & business" to listOf(
            "stock", "stocks", "trading", "invest", "investing", "sharemarket", "nifty", "sensex",
            "crypto", "bitcoin", "money", "finance", "business", "startup", "entrepreneur",
            "mutualfund", "sip", "passiveincome",
        ),
        "Music & dance" to listOf(
            "music", "song", "singing", "cover", "dance", "dancer", "rap", "remix", "guitar",
            "lofi", "bollywoodsongs", "choreography",
        ),
        "Movies & TV" to listOf(
            "movie", "movies", "film", "bollywood", "hollywood", "netflix", "series", "trailer",
            "actor", "actress", "scene", "webseries", "anime", "biggboss", "bigg", "salman", "srk",
            "shahrukh", "episode", "doomsday", "marvel", "ott", "kdrama",
        ),
        "News & politics" to listOf(
            "news", "breaking", "politics", "election", "government", "modi", "parliament",
            "congress", "bjp", "debate",
        ),
        "Gaming" to listOf(
            "gaming", "gamer", "bgmi", "pubg", "freefire", "valorant", "minecraft", "gta",
            "esports", "gameplay", "ps5",
        ),
        "Travel & nature" to listOf(
            "travel", "trip", "mountains", "himalaya", "beach", "nature", "trek", "trekking",
            "wanderlust", "ladakh", "goa", "manali", "kedarnath", "rishikesh", "roadtrip", "backpacking",
        ),
        "Fashion & beauty" to listOf(
            "fashion", "outfit", "ootd", "style", "makeup", "skincare", "beauty", "hair",
            "saree", "streetwear", "grwm", "shirt", "pants", "shacket", "jacket", "sneakers", "kurta",
            "dress", "jeans", "menswear", "womenswear", "baddie", "styles", "wardrobe", "jacquard",
        ),
        "Learning & facts" to listOf(
            "facts", "knowledge", "education", "learn", "study", "science", "history", "upsc",
            "motivation", "tips", "didyouknow", "explained", "psychology", "space", "universe",
            "planet", "nasa", "galaxy", "physics", "betelgeuse", "geography", "revision", "mcq", "bpsc",
        ),
        "Pets & animals" to listOf(
            "dog", "dogs", "cat", "cats", "puppy", "kitten", "pet", "pets", "animal", "animals",
        ),
        "Shopping & deals" to listOf(
            "sale", "discount", "offer", "deal", "deals", "amazonfinds", "meesho", "flipkart",
            "unboxing", "haul", "budget", "cheap", "giveaway", "shopping", "% off",
        ),
        "Spiritual & astrology" to listOf(
            "tarot", "astrology", "zodiac", "horoscope", "mahadev", "krishna", "bhakti", "temple",
            "spiritual", "meditation", "manifest", "manifestation",
        ),
        "Relationships" to listOf(
            "love", "couple", "couplegoals", "relationship", "girlfriend", "boyfriend",
            "wedding", "breakup", "crush",
        ),
    )

    /**
     * Short keywords (≤3 chars, like "ai" or "ipl") must match a whole word; longer ones
     * may start a word, so "cricket" also matches "#cricketlovers". Emoji match anywhere.
     */
    fun classify(text: String): String {
        if (text.isBlank()) return OTHER
        val haystack = text.lowercase().split(Regex("\\s+")).filterNot { it in genericHashtags }.joinToString(" ")
        val tokens = haystack.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        fun matches(kw: String): Boolean = when {
            kw.any { !it.isLetterOrDigit() } -> haystack.contains(kw)
            kw.length <= 3 -> tokens.any { it == kw }
            else -> tokens.any { it.startsWith(kw) }
        }

        var best = OTHER
        var bestScore = 0
        for ((topic, keywords) in topics) {
            val score = keywords.count(::matches)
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
