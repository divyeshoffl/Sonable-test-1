package app.sonable.text

/**
 * Rewrites written English into the way it is spoken, before it reaches the voice:
 * money, years, decades, times, decimals, units, Roman numerals, abbreviations, hyphenated
 * words and SHOUTED words. Voice engines either misread these or pause in the wrong place.
 */
object EnglishNormalizer {

    fun apply(input: String): String {
        var t = URL.replace(input, "link")
        t = t.replace(Regex("#(?=\\d)"), "number ")
        t = THOUSANDS.replace(t, "")
        t = currency(t)
        t = decades(t)
        t = ranges(t)
        t = years(t)
        t = times(t)
        t = units(t)
        t = decimals(t)
        t = romans(t)
        t = abbreviations(t)
        t = HYPHEN.replace(t, " ")
        t = shouting(t)
        return t
    }

    // ------------------------------------------------------------------ number words

    private val ONES = arrayOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
        "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val TENS = arrayOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun words(n: Long): String {
        if (n < 0) return "minus " + words(-n)
        if (n < 20) return ONES[n.toInt()]
        if (n < 100) return TENS[(n / 10).toInt()] + if (n % 10 != 0L) "-" + ONES[(n % 10).toInt()] else ""
        if (n < 1000) return ONES[(n / 100).toInt()] + " hundred" + if (n % 100 != 0L) " " + words(n % 100) else ""
        for ((size, name) in listOf(1_000_000_000_000L to "trillion", 1_000_000_000L to "billion", 1_000_000L to "million", 1000L to "thousand")) {
            if (n >= size) return words(n / size) + " " + name + if (n % size != 0L) " " + words(n % size) else ""
        }
        return n.toString()
    }

    fun words(n: Int) = words(n.toLong())

    fun ordinal(n: Int): String {
        val w = words(n)
        val cut = maxOf(w.lastIndexOf(' '), w.lastIndexOf('-')) + 1
        val head = w.substring(0, cut)
        val last = w.substring(cut)
        val ord = when (last) {
            "one" -> "first"; "two" -> "second"; "three" -> "third"; "five" -> "fifth"; "eight" -> "eighth"
            "nine" -> "ninth"; "twelve" -> "twelfth"
            else -> if (last.endsWith("y")) last.dropLast(1) + "ieth" else last + "th"
        }
        return head + ord
    }

    /** 1998 -> nineteen ninety-eight, 2005 -> two thousand five, 1905 -> nineteen oh five. */
    fun year(y: Int): String {
        if (y in 2000..2009) return "two thousand" + if (y > 2000) " " + words(y - 2000) else ""
        val hi = y / 100
        val lo = y % 100
        return when {
            lo == 0 -> words(hi) + " hundred"
            lo < 10 -> words(hi) + " oh " + words(lo)
            else -> words(hi) + " " + words(lo)
        }
    }

    private fun digits(s: String) = s.map { if (it.isDigit()) ONES[it - '0'] else "" }.filter { it.isNotEmpty() }.joinToString(" ")

    /** "23.5" -> twenty-three point five */
    private fun decimal(s: String): String {
        val parts = s.split('.')
        val whole = parts[0].toLongOrNull()?.let { words(it) } ?: parts[0]
        return if (parts.size > 1 && parts[1].isNotEmpty()) "$whole point ${digits(parts[1])}" else whole
    }

    // ------------------------------------------------------------------ rules

    private val URL = Regex("""\b(?:https?://|www\.)[^\s"”)\]]+?(?=[.,;:!?]?(?:\s|$|["”)\]]))""", RegexOption.IGNORE_CASE)
    private val THOUSANDS = Regex("(?<=\\d),(?=\\d{3}(?!\\d))")
    private val HYPHEN = Regex("(?<=[A-Za-z])-(?=[A-Za-z])")

    private val CURRENCY = Regex(
        """(?<![\w.])(\$|£|€|₹|Rs\.?\s?|INR\s?|USD\s?)(\d+(?:\.\d+)?)(?:\s?(thousand|million|billion|trillion|k|m|bn)\b)?""",
        RegexOption.IGNORE_CASE
    )

    private fun currency(t: String): String = CURRENCY.replace(t) { m ->
        val sym = m.groupValues[1].trim().lowercase().removeSuffix(".")
        val (one, many, sub1, subN) = when (sym) {
            "$", "usd" -> listOf("dollar", "dollars", "cent", "cents")
            "£" -> listOf("pound", "pounds", "penny", "pence")
            "€" -> listOf("euro", "euros", "cent", "cents")
            else -> listOf("rupee", "rupees", "paisa", "paise") // ₹, Rs, INR
        }
        val amount = m.groupValues[2]
        val scale = m.groupValues[3].lowercase().let {
            when (it) { "k" -> "thousand"; "m" -> "million"; "bn" -> "billion"; else -> it }
        }
        if (scale.isNotEmpty()) return@replace "${decimal(amount)} $scale $many"
        val parts = amount.split('.')
        val main = parts[0].toLongOrNull() ?: return@replace m.value
        val cents = if (parts.size > 1 && parts[1].length == 2) parts[1].toInt() else null
        if (parts.size > 1 && cents == null) return@replace "${decimal(amount)} $many"
        val mainWords = "${words(main)} ${if (main == 1L) one else many}"
        when {
            cents == null || cents == 0 -> mainWords
            main == 0L -> "${words(cents)} ${if (cents == 1) sub1 else subN}"
            else -> "$mainWords and ${words(cents)} ${if (cents == 1) sub1 else subN}"
        }
    }

    private val DECADE = Regex("""\b(1[0-9]|20)(\d)0['’]?s\b""")
    private val SHORT_DECADE = Regex("""(?:['’]|(?<=\bthe ))([2-9])0['’]?s\b""")

    private fun tensPlural(d: Int) = TENS[d].dropLast(1) + "ies"

    private fun decades(t: String): String {
        var s = DECADE.replace(t) { m ->
            val century = m.groupValues[1].toInt()
            val d = m.groupValues[2].toInt()
            when {
                century == 20 && d == 0 -> "two thousands"
                d == 0 -> words(century) + " hundreds"
                d == 1 -> words(century) + " tens"
                else -> words(century) + " " + tensPlural(d)
            }
        }
        s = SHORT_DECADE.replace(s) { m -> tensPlural(m.groupValues[1].toInt()) }
        return s
    }

    private val YEAR = Regex("""(?<![\d.,$£€₹])\b(1[1-9]\d\d|20\d\d)\b(?![.,]\d|\d|%)""")
    private val MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec"
    private val YEAR_BEFORE = Regex(
        """(?:\b(?:in|of|since|by|from|until|till|to|year|years|circa|c\.|around|before|after|during|summer|winter|spring|autumn|fall|early|late|mid|between|and|$MONTHS)\.?|\d(?:st|nd|rd|th)?,)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val YEAR_AFTER = Regex("""^\s?(AD|BC|BCE|CE|A\.D\.|B\.C\.)\b""")

    private fun years(t: String): String = YEAR.replace(t) { m ->
        val before = t.substring(maxOf(0, m.range.first - 16), m.range.first)
        val after = t.substring(m.range.last + 1, minOf(t.length, m.range.last + 8))
        if (YEAR_BEFORE.containsMatchIn(before) || YEAR_AFTER.containsMatchIn(after)) year(m.value.toInt()) else m.value
    }

    private val TIME = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b(?:\s?([AaPp])(\.?)\s?[Mm](?![a-z])(\.?))?""")
    private val HOUR_AMPM = Regex("""\b(1[0-2]|[1-9])\s?([AaPp])(\.?)\s?[Mm](?![a-z])(\.?)""")

    /** "p.m." swallows its last dot, so put a full stop back if the sentence ended there; "pm." keeps its stop. */
    private fun ampmStop(t: String, m: MatchResult, dot1: Int, dot2: Int): String = when {
        m.groupValues[dot2].isEmpty() -> ""
        m.groupValues[dot1].isEmpty() -> "."
        else -> endStop(t, m.range.last + 1)
    }

    private fun times(t: String): String {
        var s = TIME.replace(t) { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            val ap = m.groupValues[3]
            val hw = words(h)
            val mw = when {
                min == 0 -> if (ap.isEmpty()) " o'clock" else ""
                min < 10 -> " oh " + words(min)
                else -> " " + words(min)
            }
            hw + mw + if (ap.isNotEmpty()) " ${ap.uppercase()}M" + ampmStop(t, m, 4, 5) else ""
        }
        val s0 = s
        s = HOUR_AMPM.replace(s0) { m ->
            words(m.groupValues[1].toInt()) + " ${m.groupValues[2].uppercase()}M" + ampmStop(s0, m, 3, 4)
        }
        return s
    }

    private val RANGE = Regex("""\b(\d{1,4})\s?[-–]\s?(\d{1,4})\b(?![-–]\d)""")
    private fun ranges(t: String) = RANGE.replace(t) { m ->
        val (a, b) = m.destructured
        if (a == b) "$a $b" else "$a to $b" // "20-20 vision" stays "twenty twenty"
    }

    private val UNIT_NAMES = mapOf(
        "km" to "kilometers", "kg" to "kilograms", "cm" to "centimeters", "mm" to "millimeters",
        "mph" to "miles per hour", "kph" to "kilometers per hour", "km/h" to "kilometers per hour",
        "lb" to "pounds", "lbs" to "pounds", "oz" to "ounces", "ft" to "feet", "mi" to "miles",
        "°c" to "degrees Celsius", "°f" to "degrees Fahrenheit", "°" to "degrees", "ml" to "milliliters",
    )
    private val UNIT = Regex("""\b(\d+(?:\.\d+)?)\s?(km/h|km|kg|cm|mm|mph|kph|lbs|lb|oz|ft|mi|ml|°[CF]|°)(?![\w/])""", RegexOption.IGNORE_CASE)

    private fun units(t: String) = UNIT.replace(t) { m ->
        val n = m.groupValues[1]
        var name = UNIT_NAMES[m.groupValues[2].lowercase()] ?: return@replace m.value
        if (n == "1") name = when (name) {
            "feet" -> "foot"; "degrees" -> "degree"; "degrees Celsius" -> "degree Celsius"
            "degrees Fahrenheit" -> "degree Fahrenheit"; else -> name.replace(Regex("s(?= per|$)"), "")
        }
        "${decimal(n)} $name"
    }

    private val DECIMAL = Regex("""(?<![\d.])(\d+)\.(\d+)(?!\d|\.\d)""")
    private fun decimals(t: String) = DECIMAL.replace(t) { m -> decimal(m.value) }

    // Roman numerals: "Chapter IV" -> Chapter four, "Henry VIII" -> Henry the Eighth.
    private val ROMAN_VAL = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)

    fun romanValue(r: String): Int? {
        if (r.isEmpty() || !r.all { it in ROMAN_VAL }) return null
        var total = 0
        for (i in r.indices) {
            val v = ROMAN_VAL.getValue(r[i])
            val next = if (i + 1 < r.length) ROMAN_VAL.getValue(r[i + 1]) else 0
            total += if (v < next) -v else v
        }
        // Reject non-canonical strings like "IIII" or "VX".
        return if (toRoman(total) == r) total else null
    }

    private fun toRoman(n: Int): String {
        var x = n
        val sb = StringBuilder()
        for ((v, s) in listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")) {
            while (x >= v) { sb.append(s); x -= v }
        }
        return sb.toString()
    }

    private val ROMAN_CARDINAL = Regex(
        """\b(Chapter|Part|Book|Volume|Vol\.?|Act|Scene|Section|Article|Appendix|Phase|Stage|Level|Type|Class|Grade|Round|Season|Episode|War|Canto|Psalm|Track|Year|Unit|Lesson|Step)\s+([IVXLCDM]{1,7})\b""",
        RegexOption.IGNORE_CASE
    )
    private val ROMAN_REGNAL = Regex("""\b([A-Z][a-z]+)\s+([IVX]{2,5}|V)\b(?!['’]?[a-z])""")

    private fun romans(t: String): String {
        var s = ROMAN_CARDINAL.replace(t) { m ->
            val v = romanValue(m.groupValues[2]) ?: return@replace m.value
            "${m.groupValues[1].removeSuffix(".")} ${words(v)}"
        }
        s = ROMAN_REGNAL.replace(s) { m ->
            val v = romanValue(m.groupValues[2]) ?: return@replace m.value
            if (v < 2 || v > 30) m.value else "${m.groupValues[1]} the ${ordinal(v)}"
        }
        return s
    }

    // Abbreviations. Titles before a name never end a sentence; the others keep their full stop
    // when the next word starts a new sentence.
    private val TITLES = linkedMapOf(
        "Mr" to "Mister", "Mrs" to "Missus", "Ms" to "Miz", "Dr" to "Doctor", "Prof" to "Professor",
        "Rev" to "Reverend", "Hon" to "Honorable", "Capt" to "Captain", "Lt" to "Lieutenant",
        "Sgt" to "Sergeant", "Col" to "Colonel", "Gen" to "General", "Gov" to "Governor", "Sen" to "Senator",
        "Rep" to "Representative", "Pres" to "President", "Fr" to "Father", "Mt" to "Mount", "Ft" to "Fort",
        "Supt" to "Superintendent", "Insp" to "Inspector", "Det" to "Detective", "Cpl" to "Corporal",
        "Pvt" to "Private", "Adm" to "Admiral", "Cmdr" to "Commander",
    )
    private val TITLE_RE = Regex("""\b(${TITLES.keys.joinToString("|")})\.\s+(?=[A-Z])""")
    private val ST_SAINT = Regex("""\bSt\.\s+(?=[A-Z])""")
    private val ST_STREET = Regex("""(?<=[A-Z][a-z]{1,20}\s)St\.?(?=[\s,;:!?)]|$)""")
    private val SR = Regex("""(?<=[A-Z][a-z]{1,20},?\s)Sr\.""")
    private val JR = Regex("""(?<=[A-Z][a-z]{1,20},?\s)Jr\.""")
    private val GENERAL = linkedMapOf(
        "etc" to "et cetera", "vs" to "versus", "approx" to "approximately", "Inc" to "Incorporated",
        "Ltd" to "Limited", "Corp" to "Corporation", "Dept" to "Department", "Ave" to "Avenue",
        "Rd" to "Road", "Blvd" to "Boulevard", "Apt" to "Apartment", "Est" to "Established",
    )
    private val GENERAL_RE = Regex("""\b(${GENERAL.keys.joinToString("|")})\.""")
    private val EG = Regex("""\be\.\s?g\.(?=\s|,|$)""", RegexOption.IGNORE_CASE)
    private val IE = Regex("""\bi\.\s?e\.(?=\s|,|$)""", RegexOption.IGNORE_CASE)
    private val VS = Regex("""\bvs\b(?!\.)""")
    private val BEFORE_NUMBER = linkedMapOf(
        "No" to "number", "Nos" to "numbers", "Vol" to "volume", "Ch" to "chapter", "Chap" to "chapter",
        "pp" to "pages", "p" to "page", "Fig" to "figure", "Ex" to "example", "Pt" to "part",
    )
    private val BEFORE_NUMBER_RE = Regex("""\b(${BEFORE_NUMBER.keys.joinToString("|")})\.\s?(?=\d)""", RegexOption.IGNORE_CASE)
    private val MONTH_FULL = mapOf(
        "jan" to "January", "feb" to "February", "mar" to "March", "apr" to "April", "jun" to "June",
        "jul" to "July", "aug" to "August", "sep" to "September", "sept" to "September", "oct" to "October",
        "nov" to "November", "dec" to "December",
    )
    private val MONTH_ABBR = Regex("""\b(Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sept|Sep|Oct|Nov|Dec)\.?\s+(?=\d)""")

    /** Keeps a full stop when the abbreviation also ended the sentence. */
    private fun endStop(t: String, end: Int): String {
        var i = end
        while (i < t.length && t[i] == ' ') i++
        return if (i >= t.length || t[i].isUpperCase() || t[i] == '"' || t[i] == '“') "." else ""
    }

    private fun abbreviations(input: String): String {
        var t = input
        t = TITLE_RE.replace(t) { m -> TITLES.getValue(m.groupValues[1]) + " " }
        t = ST_SAINT.replace(t, "Saint ")
        t = ST_STREET.replace(t, "Street")
        t = SR.replace(t, "Senior")
        t = JR.replace(t, "Junior")
        t = BEFORE_NUMBER_RE.replace(t) { m ->
            BEFORE_NUMBER.entries.first { it.key.equals(m.groupValues[1], ignoreCase = true) }.value + " "
        }
        t = MONTH_ABBR.replace(t) { m -> MONTH_FULL.getValue(m.groupValues[1].lowercase()) + " " }
        t = GENERAL_RE.replace(t) { m -> GENERAL.getValue(m.groupValues[1]) + endStop(t, m.range.last + 1) }
        t = EG.replace(t) { m -> "for example" + endStop(t, m.range.last + 1) }
        t = IE.replace(t) { m -> "that is" + endStop(t, m.range.last + 1) }
        t = VS.replace(t, "versus")
        t = Regex("""\b([AaPp])\.[Mm]\.""").replace(t) { m -> "${m.groupValues[1].uppercase()}M" + endStop(t, m.range.last + 1) }
        return t
    }

    // SHOUTED words read as words, not spelled out; real acronyms are left alone.
    private val ACRONYMS = setOf(
        "FBI", "CIA", "USA", "UK", "US", "NFL", "NBA", "NHL", "MLB", "NCAA", "NASA", "BBC", "CNN", "CEO", "CFO",
        "TV", "DNA", "ATM", "ID", "OK", "NYC", "LA", "DC", "UN", "EU", "AI", "GPS", "SUV", "VIP", "IQ", "ASAP",
        "NATO", "FAQ", "PDF", "USB", "HIV", "AIDS", "CPR", "ER", "ICU", "MRI", "RSVP", "UFO", "DVD", "CD", "PC",
        "MP", "BMW", "IBM", "NYPD", "LAPD", "MIT", "UCLA", "IRS", "DMV", "PTSD", "ADHD", "OCD", "MBA", "PHD",
        "UNESCO", "UNICEF", "COVID", "LOL", "OMG", "WTF", "BTW", "TBH", "SOS", "AM", "PM", "AD", "BC", "BCE",
        "CE", "II", "III", "IV", "VI", "VII", "VIII", "IX", "XI", "XII", "XIV", "XV", "XX", "QB", "MVP", "NDA",
        "HR", "PR", "IT", "ESPN", "HBO", "NPR", "PBS", "SAT", "GPA", "ACT", "RN", "MD", "DJ", "VR", "OKAY",
    )
    private val CAPS = Regex("""\b[A-Z][A-Z'’]+\b""")

    private fun shouting(t: String): String {
        val words = CAPS.findAll(t).toList()
        if (words.isEmpty()) return t
        val sb = StringBuilder(t)
        for ((i, m) in words.withIndex()) {
            val w = m.value
            if (w.uppercase() in ACRONYMS && w != "OKAY") continue
            val prevAdjacent = i > 0 && words[i - 1].range.last + 2 >= m.range.first
            val nextAdjacent = i + 1 < words.size && m.range.last + 2 >= words[i + 1].range.first
            val letters = w.count { it.isLetter() }
            if (letters >= 4 || ((prevAdjacent || nextAdjacent) && letters >= 2)) {
                val fixed = w[0] + w.substring(1).lowercase()
                for (k in fixed.indices) sb.setCharAt(m.range.first + k, fixed[k])
            }
        }
        return sb.toString()
    }
}
