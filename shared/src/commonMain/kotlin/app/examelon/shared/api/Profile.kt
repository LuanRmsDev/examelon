package app.examelon.shared.api

import app.examelon.shared.examLabel
import kotlinx.serialization.Serializable

/** One choice in a question the learner answers about themselves: what is stored, and what they read. */
data class ProfileChoice(val code: String, val label: String)

/**
 * The questions asked after signing up, and what each may answer. The server accepts only these codes; the app draws its
 * pickers from the same lists, so the two never disagree. A code is stored, never a label.
 */
object ProfileOptions {
    const val OTHER_LANGUAGE = "other"
    const val NO_EXAM = "none"

    val languages = listOf(
        "pt" to "Portuguese", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian", "ar" to "Arabic",
        "zh" to "Chinese", "hi" to "Hindi", "bn" to "Bengali", "ur" to "Urdu", "ja" to "Japanese", "ko" to "Korean",
        "ru" to "Russian", "uk" to "Ukrainian", "pl" to "Polish", "tr" to "Turkish", "fa" to "Persian", "vi" to "Vietnamese",
        "id" to "Indonesian", "th" to "Thai", "nl" to "Dutch", "el" to "Greek", "he" to "Hebrew", OTHER_LANGUAGE to "Another language",
    ).map { ProfileChoice(it.first, it.second) }

    val goals = listOf(
        "exam" to "Pass an English exam", "study" to "Study abroad", "work" to "Get ahead at work", "job" to "Find a job abroad",
        "travel" to "Travel and live abroad", "improve" to "Improve my English in general",
    ).map { ProfileChoice(it.first, it.second) }

    /** The exams the app has content for, then "none". */
    val exams = listOf(
        "ielts_academic", "ielts_general", "toefl_ibt", "cambridge_b2_first", "cambridge_c1_advanced", "cambridge_c2_proficiency",
        "toeic_lr", "det", "pte_academic", "svar",
    ).map { ProfileChoice(it, examLabel(it)) } + ProfileChoice(NO_EXAM, "No exam, I just want to improve")

    /** Minutes a day the learner wants to practise. */
    val dailyMinutes = listOf(10, 20, 30, 60)

    const val OTHER_COUNTRY = "other"

    /**
     * Where the learner lives, every country of the ISO 3166-1 list in alphabetical order, then "Another country". Optional. Not their
     * nationality: it is only used for things that depend on the place (exam dates, later prices and taxes). The screen has a search,
     * so the list can be long.
     */
    val countries = listOf(
        "AF" to "Afghanistan", "AX" to "Åland Islands", "AL" to "Albania", "DZ" to "Algeria", 
        "AS" to "American Samoa", "AD" to "Andorra", "AO" to "Angola", "AI" to "Anguilla", 
        "AQ" to "Antarctica", "AG" to "Antigua and Barbuda", "AR" to "Argentina", "AM" to "Armenia", 
        "AW" to "Aruba", "AU" to "Australia", "AT" to "Austria", "AZ" to "Azerbaijan", 
        "BS" to "Bahamas", "BH" to "Bahrain", "BD" to "Bangladesh", "BB" to "Barbados", 
        "BY" to "Belarus", "BE" to "Belgium", "BZ" to "Belize", "BJ" to "Benin", 
        "BM" to "Bermuda", "BT" to "Bhutan", "BO" to "Bolivia", "BA" to "Bosnia and Herzegovina", 
        "BW" to "Botswana", "BV" to "Bouvet Island", "BR" to "Brazil", "IO" to "British Indian Ocean Territory", 
        "VG" to "British Virgin Islands", "BN" to "Brunei", "BG" to "Bulgaria", "BF" to "Burkina Faso", 
        "BI" to "Burundi", "KH" to "Cambodia", "CM" to "Cameroon", "CA" to "Canada", 
        "CV" to "Cape Verde", "BQ" to "Caribbean Netherlands", "KY" to "Cayman Islands", "CF" to "Central African Republic", 
        "TD" to "Chad", "CL" to "Chile", "CN" to "China", "CX" to "Christmas Island", 
        "CC" to "Cocos (Keeling) Islands", "CO" to "Colombia", "KM" to "Comoros", "CG" to "Congo - Brazzaville", 
        "CD" to "Congo - Kinshasa", "CK" to "Cook Islands", "CR" to "Costa Rica", "CI" to "Côte d'Ivoire", 
        "HR" to "Croatia", "CU" to "Cuba", "CW" to "Curaçao", "CY" to "Cyprus", 
        "CZ" to "Czechia", "DK" to "Denmark", "DJ" to "Djibouti", "DM" to "Dominica", 
        "DO" to "Dominican Republic", "EC" to "Ecuador", "EG" to "Egypt", "SV" to "El Salvador", 
        "GQ" to "Equatorial Guinea", "ER" to "Eritrea", "EE" to "Estonia", "SZ" to "Eswatini", 
        "ET" to "Ethiopia", "FK" to "Falkland Islands", "FO" to "Faroe Islands", "FJ" to "Fiji", 
        "FI" to "Finland", "FR" to "France", "GF" to "French Guiana", "PF" to "French Polynesia", 
        "TF" to "French Southern Territories", "GA" to "Gabon", "GM" to "Gambia", "GE" to "Georgia", 
        "DE" to "Germany", "GH" to "Ghana", "GI" to "Gibraltar", "GR" to "Greece", 
        "GL" to "Greenland", "GD" to "Grenada", "GP" to "Guadeloupe", "GU" to "Guam", 
        "GT" to "Guatemala", "GG" to "Guernsey", "GN" to "Guinea", "GW" to "Guinea-Bissau", 
        "GY" to "Guyana", "HT" to "Haiti", "HM" to "Heard and McDonald Islands", "HN" to "Honduras", 
        "HK" to "Hong Kong SAR China", "HU" to "Hungary", "IS" to "Iceland", "IN" to "India", 
        "ID" to "Indonesia", "IR" to "Iran", "IQ" to "Iraq", "IE" to "Ireland", 
        "IM" to "Isle of Man", "IL" to "Israel", "IT" to "Italy", "JM" to "Jamaica", 
        "JP" to "Japan", "JE" to "Jersey", "JO" to "Jordan", "KZ" to "Kazakhstan", 
        "KE" to "Kenya", "KI" to "Kiribati", "KW" to "Kuwait", "KG" to "Kyrgyzstan", 
        "LA" to "Laos", "LV" to "Latvia", "LB" to "Lebanon", "LS" to "Lesotho", 
        "LR" to "Liberia", "LY" to "Libya", "LI" to "Liechtenstein", "LT" to "Lithuania", 
        "LU" to "Luxembourg", "MO" to "Macao SAR China", "MG" to "Madagascar", "MW" to "Malawi", 
        "MY" to "Malaysia", "MV" to "Maldives", "ML" to "Mali", "MT" to "Malta", 
        "MH" to "Marshall Islands", "MQ" to "Martinique", "MR" to "Mauritania", "MU" to "Mauritius", 
        "YT" to "Mayotte", "MX" to "Mexico", "FM" to "Micronesia", "MD" to "Moldova", 
        "MC" to "Monaco", "MN" to "Mongolia", "ME" to "Montenegro", "MS" to "Montserrat", 
        "MA" to "Morocco", "MZ" to "Mozambique", "MM" to "Myanmar (Burma)", "NA" to "Namibia", 
        "NR" to "Nauru", "NP" to "Nepal", "NL" to "Netherlands", "NC" to "New Caledonia", 
        "NZ" to "New Zealand", "NI" to "Nicaragua", "NE" to "Niger", "NG" to "Nigeria", 
        "NU" to "Niue", "NF" to "Norfolk Island", "KP" to "North Korea", "MK" to "North Macedonia", 
        "MP" to "Northern Mariana Islands", "NO" to "Norway", "OM" to "Oman", "PK" to "Pakistan", 
        "PW" to "Palau", "PS" to "Palestinian Territories", "PA" to "Panama", "PG" to "Papua New Guinea", 
        "PY" to "Paraguay", "PE" to "Peru", "PH" to "Philippines", "PN" to "Pitcairn Islands", 
        "PL" to "Poland", "PT" to "Portugal", "PR" to "Puerto Rico", "QA" to "Qatar", 
        "RE" to "Réunion", "RO" to "Romania", "RU" to "Russia", "RW" to "Rwanda", 
        "WS" to "Samoa", "SM" to "San Marino", "ST" to "São Tomé and Príncipe", "SA" to "Saudi Arabia", 
        "SN" to "Senegal", "RS" to "Serbia", "SC" to "Seychelles", "SL" to "Sierra Leone", 
        "SG" to "Singapore", "SX" to "Sint Maarten", "SK" to "Slovakia", "SI" to "Slovenia", 
        "SB" to "Solomon Islands", "SO" to "Somalia", "ZA" to "South Africa", "GS" to "South Georgia and South Sandwich Islands", 
        "KR" to "South Korea", "SS" to "South Sudan", "ES" to "Spain", "LK" to "Sri Lanka", 
        "BL" to "St. Barthélemy", "SH" to "St. Helena", "KN" to "St. Kitts and Nevis", "LC" to "St. Lucia", 
        "MF" to "St. Martin", "PM" to "St. Pierre and Miquelon", "VC" to "St. Vincent and Grenadines", "SD" to "Sudan", 
        "SR" to "Suriname", "SJ" to "Svalbard and Jan Mayen", "SE" to "Sweden", "CH" to "Switzerland", 
        "SY" to "Syria", "TW" to "Taiwan", "TJ" to "Tajikistan", "TZ" to "Tanzania", 
        "TH" to "Thailand", "TL" to "Timor-Leste", "TG" to "Togo", "TK" to "Tokelau", 
        "TO" to "Tonga", "TT" to "Trinidad and Tobago", "TN" to "Tunisia", "TR" to "Türkiye (Turkey)", 
        "TM" to "Turkmenistan", "TC" to "Turks and Caicos Islands", "TV" to "Tuvalu", "UM" to "U.S. Outlying Islands", 
        "VI" to "U.S. Virgin Islands", "UG" to "Uganda", "UA" to "Ukraine", "AE" to "United Arab Emirates", 
        "GB" to "United Kingdom", "US" to "United States", "UY" to "Uruguay", "UZ" to "Uzbekistan", 
        "VU" to "Vanuatu", "VA" to "Vatican City", "VE" to "Venezuela", "VN" to "Vietnam", 
        "WF" to "Wallis and Futuna", "EH" to "Western Sahara", "YE" to "Yemen", "ZM" to "Zambia", 
        "ZW" to "Zimbabwe",
        OTHER_COUNTRY to "Another country",
    ).map { ProfileChoice(it.first, it.second) }

    /**
     * The choices that match what the learner typed, keeping the list's order: capitals and accents do not matter ("turkiye" finds
     * "Türkiye"), a word may start anywhere in the name, and an empty search keeps everything. Names that start with the text come first.
     */
    fun search(choices: List<ProfileChoice>, query: String): List<ProfileChoice> {
        val q = fold(query)
        if (q.isEmpty()) return choices
        val matches = choices.filter { q in fold(it.label) }
        return matches.filter { fold(it.label).startsWith(q) } + matches.filterNot { fold(it.label).startsWith(q) }
    }

    private fun fold(text: String): String = buildString {
        for (c in text.trim().lowercase()) append(ACCENTS[c] ?: c)
    }

    private val ACCENTS: Map<Char, Char> = buildMap {
        "àáâãäå".forEach { put(it, 'a') }; "çćč".forEach { put(it, 'c') }; "èéêë".forEach { put(it, 'e') }; "ìíîï".forEach { put(it, 'i') }
        "ñń".forEach { put(it, 'n') }; "òóôõöø".forEach { put(it, 'o') }; "ùúûü".forEach { put(it, 'u') }; "ýÿ".forEach { put(it, 'y') }
        "šś".forEach { put(it, 's') }; "žźż".forEach { put(it, 'z') }; put('ł', 'l'); put('ğ', 'g'); put('ı', 'i'); put('’', '\'')
    }

    const val MAX_GOALS = 3
    const val MAX_NAME = 60

    /** Examelon is for learners of 13 and over. The year of birth is enough to tell; the exact date is not asked. */
    const val MINIMUM_AGE = 13
    private const val OLDEST = 100

    fun oldestBirthYear(currentYear: Int) = currentYear - OLDEST
    fun youngestBirthYear(currentYear: Int) = currentYear - MINIMUM_AGE

    /** The name as it will be stored: trimmed, and null when empty. */
    fun cleanName(name: String?): String? = name?.trim()?.takeIf { it.isNotEmpty() }

    /** Why [birthYear] cannot be accepted, in words for the learner, or null. */
    fun birthYearProblem(birthYear: Int?, currentYear: Int): String? = when {
        birthYear == null -> "Enter the year you were born, for example 1998."
        birthYear > youngestBirthYear(currentYear) -> "Examelon is for learners aged $MINIMUM_AGE and over."
        birthYear < oldestBirthYear(currentYear) -> "Enter the year you were born, for example 1998."
        else -> null
    }

    /** Why [request] cannot be saved, in words for the learner, or null when it can. */
    fun problem(request: ProfileRequest, currentYear: Int): String? = when {
        cleanName(request.displayName)?.let { it.length > MAX_NAME || it.any { c -> c.isISOControl() } } == true -> "Your name can have up to $MAX_NAME letters."
        birthYearProblem(request.birthYear, currentYear) != null -> birthYearProblem(request.birthYear, currentYear)
        request.country != null && countries.none { it.code == request.country } -> "Choose your country from the list."
        languages.none { it.code == request.nativeLanguage } -> "Choose your native language."
        request.goals.isEmpty() -> "Choose at least one goal."
        request.goals.size > MAX_GOALS -> "Choose up to $MAX_GOALS goals."
        request.goals.distinct().size != request.goals.size || request.goals.any { g -> goals.none { it.code == g } } -> "Choose your goals from the list."
        exams.none { it.code == request.targetExam } -> "Choose a target exam, or none."
        request.dailyMinutes !in dailyMinutes -> "Choose how long you can practise each day."
        else -> null
    }
}

/** `PUT /v1/me/profile`: what the learner says about themselves. All of it is required; "none" and "unknown" are answers. */
@Serializable
data class ProfileRequest(
    val nativeLanguage: String,
    val goals: List<String>,
    val targetExam: String,
    val dailyMinutes: Int,
    /** What to call the learner. Optional. */
    val displayName: String? = null,
    /** The year of birth, to keep the app to learners of 13 and over. Required. */
    val birthYear: Int = 0,
    /** Where the learner lives, optional. */
    val country: String? = null,
)

/** `GET /v1/me/profile`. [completed] is false until the learner has answered once; the app then asks the questions. */
@Serializable
data class ProfileResponse(
    val completed: Boolean = false,
    val nativeLanguage: String? = null,
    val goals: List<String> = emptyList(),
    val targetExam: String? = null,
    val dailyMinutes: Int? = null,
    val displayName: String? = null,
    val birthYear: Int? = null,
    val country: String? = null,
)
