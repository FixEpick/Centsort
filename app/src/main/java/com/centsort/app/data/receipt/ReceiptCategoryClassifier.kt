package com.centsort.app.data.receipt

import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.data.local.model.CategoryType
import com.centsort.app.domain.model.Category
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Локальный классификатор категории чека (без сети).
 * 1) Ищет в истории категорию предыдущего чека с тем же seller_inn / seller_name.
 * 2) Иначе сопоставляет продавца и позиции с словарём ключевых слов
 *    (кириллица + транслит/латиница OCR) и именами пользовательских категорий.
 */
@Singleton
class ReceiptCategoryClassifier @Inject constructor(
    private val database: CentsortDatabase
) {

    suspend fun suggestCategory(
        sellerName: String?,
        sellerInn: String?,
        lineItemNames: List<String>,
        categories: List<Category>
    ): String? {
        val eligible = categories.filter {
            it.type == CategoryType.EXPENSE && !it.isArchived
        }
        if (eligible.isEmpty()) return null

        // 1. История: тот же ИНН или имя продавца
        sellerInn?.takeIf { it.isNotBlank() }?.let { inn ->
            database.receiptDao().findLastCategoryIdBySellerInn(inn)?.let { id ->
                if (eligible.any { it.id == id }) return id
            }
        }
        sellerName?.trim()?.takeIf { it.isNotBlank() }?.let { name ->
            database.receiptDao().findLastCategoryIdBySellerName(name)?.let { id ->
                if (eligible.any { it.id == id }) return id
            }
        }

        // 2. Ключевые слова по продавцу и позициям
        val text = buildString {
            sellerName?.let { append(it).append(' ') }
            lineItemNames.forEach { append(it).append(' ') }
        }
        return classifyByKeywords(text, eligible)
    }

    companion object {

        /** Чистая функция для юнит-тестов: текст чека + категории → id категории. */
        fun classifyByKeywords(text: String, categories: List<Category>): String? {
            val normalizedText = normalize(text)
            if (normalizedText.isBlank()) return null
            val tokens = normalizedText.split(' ').filter { it.isNotEmpty() }.toSet()

            // 2a. Прямое совпадение имени категории в тексте чека
            categories.forEach { cat ->
                val name = normalize(cat.name)
                if (name.length >= 3 && normalizedText.contains(name)) return cat.id
            }

            // 2b. Словарные группы: баллы по числу совпавших ключевых слов
            // (кириллица + латинский транслит OCR)
            var bestGroup: KeywordGroup? = null
            var bestScore = 0
            for ((index, group) in KEYWORD_GROUPS.withIndex()) {
                var score = 0
                val translit = TRANSLIT_KEYWORDS.getOrElse(index) { emptyList() }
                for (kw in group.keywords + translit) {
                    if (kw.contains(' ')) {
                        if (normalizedText.contains(kw)) score++
                    } else if (kw in tokens) {
                        score++
                    }
                }
                if (score > bestScore) {
                    bestScore = score
                    bestGroup = group
                }
            }
            if (bestGroup == null || bestScore == 0) return null

            // Подбираем категорию пользователя по подсказкам группы
            for (hint in bestGroup.categoryHints) {
                categories.forEach { cat ->
                    val name = normalize(cat.name)
                    if (name.contains(hint)) return cat.id
                }
            }
            return null
        }

        /** Результат сопоставления заметки платежа с категорией. */
        data class NoteCategoryMatch(
            /** id существующей категории, если найдена; иначе null */
            val categoryId: String?,
            /** предлагаемое имя новой категории, если существующей нет */
            val newCategoryName: String?
        )

        private data class NoteRule(
            val keywords: List<String>,
            val newCategoryName: String,
            val categoryHints: List<String>
        )

        /** Правила для заметок СБП/переводов: ключевые слова → категория/новое имя. */
        private val NOTE_RULES = listOf(
            NoteRule(
                keywords = listOf("репетитор"),
                newCategoryName = "Репетитор",
                categoryHints = listOf("образован", "обучен", "репетитор", "учеб", "школ")
            ),
            NoteRule(
                keywords = listOf("обучение", "обучени", "курсы", "курс"),
                newCategoryName = "Обучение",
                categoryHints = listOf("образован", "обучен", "репетитор", "учеб", "школ")
            ),
            NoteRule(
                keywords = listOf("школа", "школь"),
                newCategoryName = "Школа",
                categoryHints = listOf("образован", "обучен", "репетитор", "учеб", "школ")
            ),
            NoteRule(
                keywords = listOf("квартплата", "квартплат"),
                newCategoryName = "Квартплата",
                categoryHints = listOf("жкх", "коммунал", "квартплат", "жиль", "дом")
            ),
            NoteRule(
                keywords = listOf("коммуналка", "коммуналк", "коммунальные", "жкх"),
                newCategoryName = "Коммуналка",
                categoryHints = listOf("жкх", "коммунал", "квартплат", "жиль", "дом")
            ),
            NoteRule(
                keywords = listOf("свет", "вода", "газ"),
                newCategoryName = "Коммуналка",
                categoryHints = listOf("жкх", "коммунал", "квартплат", "жиль", "дом")
            ),
            NoteRule(
                keywords = listOf("интернет"),
                newCategoryName = "Интернет",
                categoryHints = listOf("связь", "интернет", "коммуникац")
            ),
            NoteRule(
                keywords = listOf("алименты", "алимент"),
                newCategoryName = "Алименты",
                categoryHints = listOf("семь", "деть", "алимент", "ребен")
            ),
            NoteRule(
                keywords = listOf("ребенку", "детям", "дети"),
                newCategoryName = "Дети",
                categoryHints = listOf("семь", "деть", "алимент", "ребен")
            )
        )

        /**
         * Сопоставляет заметку платежа («Репетитор», «Квартплата», «Алименты»…)
         * с категориями пользователя. Возвращает id существующей категории
         * или предлагаемое имя для создания новой. null — правила не сработали.
         */
        fun matchNoteCategory(note: String, categories: List<Category>): NoteCategoryMatch? {
            val normalizedNote = normalize(note)
            if (normalizedNote.isBlank()) return null
            val rule = NOTE_RULES.firstOrNull { r ->
                r.keywords.any { normalizedNote.contains(it) }
            } ?: return null
            val eligible = categories.filter {
                it.type == CategoryType.EXPENSE && !it.isArchived
            }
            for (hint in rule.categoryHints) {
                eligible.forEach { cat ->
                    if (normalize(cat.name).contains(hint)) {
                        return NoteCategoryMatch(categoryId = cat.id, newCategoryName = null)
                    }
                }
            }
            return NoteCategoryMatch(categoryId = null, newCategoryName = rule.newCategoryName)
        }

        internal fun normalize(raw: String): String {
            return raw.lowercase()
                .replace('ё', 'е')
                .map { c ->
                    if (c in 'a'..'z' || c in 'а'..'я' || c.isDigit()) c else ' '
                }
                .joinToString("")
                .split(' ')
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        }

        /**
         * Свёртка латинских омоглифов OCR обратно в кириллицу:
         * ML Kit читает «Красное&Белое» как «KpacHoe&benoe».
         * Используется только как fallback — исходный текст приоритетнее.
         */
        fun foldOcrLookalikes(raw: String): String {
            val map = OCR_FOLD
            return raw.lowercase().map { map[it] ?: it }.joinToString("")
        }

        private val OCR_FOLD: Map<Char, Char> = mapOf(
            'a' to 'а', 'c' to 'с', 'e' to 'е', 'o' to 'о', 'p' to 'р',
            'x' to 'х', 'y' to 'у', 'k' to 'к', 'm' to 'м', 't' to 'т',
            'h' to 'н', 'b' to 'б', 'n' to 'л', 'l' to 'п', 'r' to 'г',
            'd' to 'д', 'f' to 'ф', 'g' to 'г', 'i' to 'и', 'u' to 'у',
            'v' to 'в', 'w' to 'ш', 'z' to 'з', 'j' to 'й', 'q' to 'я',
            's' to 'с',
            '0' to 'о', '3' to 'з', '4' to 'ч', '5' to 'б', '6' to 'б', '9' to 'я'
        )

        private data class KeywordGroup(
            val keywords: List<String>,
            val categoryHints: List<String>
        )

        /** Латинский транслит OCR — выровнен по индексам с KEYWORD_GROUPS. */
        private val TRANSLIT_KEYWORDS: List<List<String>> = listOf(
            // продукты/супермаркеты
            listOf(
                "magnit", "pyaterochka", "perekrestok", "ashan", "lenta",
                "vkusvill", "produkty", "supermarket", "khleb", "moloko",
                "syr", "myaso", "ryba", "ovoshchi", "frukty", "sok",
                "kofe", "chai", "sahar", "maslo", "kolbasa", "bakaleia",
                "yogurt", "tvorog", "kefir", "smetana", "yaytsa", "makarony",
                "krupa", "ris", "grechka", "sol", "spetsii", "sneki", "chipsy",
                "shokolad", "pechene", "konfety", "orehi", "semechki",
                "popkorn", "voda",
                "batareyki", "kanzelyariya", "bumaga", "tetrad", "ruchka",
                "karandash", "mylo", "shampun", "pasta", "zubnaya",
                "polotentse", "stiralny", "poroshok", "bytovaya", "khoztovary",
                "tsvety", "gorshok", "semena", "udobreniya", "instrument",
                "krepezh", "samorez", "gvozd", "shurup", "kraska", "valik",
                "kist", "plenka", "skotch", "paket", "konteyner", "folga",
                "pakety", "salfetki", "bumazhnye", "musornye"
            ),
            // транспорт/АЗС/такси
            listOf(
                "taksi", "uber", "yandeks taksi", "yandex taksi", "kivi taksi",
                "citymobil", "delimobil", "gazpromneft", "lukoil", "rosneft",
                "tatneft", "azs", "zapravka", "benzin", "dizel", "toplivo",
                "metro", "mcd", "electrichka", "aeroexpress", "troika",
                "strelka", "proezdnoy", "avtobus", "trolleybus", "tramvai",
                "marshrutka", "parking", "shtraf", "dtp", "evakuator", "moyka",
                "avtoservis", "shinomontazh", "avtomobil", "koleso", "shina",
                "motornoye maslo", "antifriz", "tosol", "akkumulyator", "akb",
                "filtr", "svechi", "remen", "tsep", "tormoz", "kolodki",
                "disk", "fary", "steklo", "shchetki", "omyvayka",
                "antidozhd", "vosk", "polirole", "deteyling", "avtomoyka"
            ),
            // жильё/ЖКХ/ремонт
            listOf(
                "zhkh", "kommunalnye", "kvartplata", "arenda", "ipoteka",
                "remont", "stroymaterialy", "oboi", "plitka", "laminat",
                "linoleum", "santekhnika", "elektrik", "elektromontazh",
                "okna", "dveri", "mebel", "divan", "krovat", "shkaf", "stol",
                "stul", "komod", "tumba", "polki", "kariniz", "shторы",
                "potolok", "natyazhnoy", "gipsokarton", "profil", "samorez",
                "dyubel", "gvozd", "shurup", "germetik", "pena montazhnaya",
                "kley", "zatirka", "smesitel", "unitaz", "rakovina", "vanna",
                "dush", "boyler", "vodonagrevatel", "schetchik",
                "elektroschetchik", "gaz", "voda", "otoplenie",
                "kanalizatsiya", "musor", "vyvoz musora", "tko",
                "upravlyayushchaya kompaniya", "uk", "tszh", "zhsk",
                "kooperativ", "kommunalnye uslugi", "kommunalnye platezhi"
            ),
            // здоровье/аптеки
            listOf(
                "apteka", "farma", "meditsina", "klinika", "bolnitsa",
                "stomatolog", "dentist", "vrach", "poliklinika",
                "laboratoriya", "analizy", "lekarstva", "lekarstvo",
                "tabletki", "kapsuly", "sirop", "maz", "gel", "sprey",
                "kapli", "vitaminy", "bady", "bad", "immunitet",
                "antibiotik", "obezbol", "zharoponizhayushchee", "protivirus",
                "protivogribkovoe", "protivoallerg", "antihistamin",
                "gomeopat", "gomeopatiya", "medtekhnika", "tonometr",
                "glyukometr", "termometr", "maska", "perchatki", "antiseptik",
                "yod", "zelenka", "pereki", "plastyr", "bint", "marlya",
                "vatnye diski", "vatnye palochki", "gigienicheskie",
                "prokladki", "tampony", "podguznik", "salfetki vlazhnye",
                "salfetki dlya"
            ),
            // маркетплейсы
            listOf(
                "wildberries", "vayldberriz", "ozon", "yandeks market",
                "aliexpress", "alibaba", "avito", "lamoda", "citilink",
                "dns", "mvideo", "eldorado", "rbt", "regard", "oldi",
                "sokolov", "leroy merlin", "petrovich", "maxidom", "hoff",
                "ikea", "divan.ru", "mebelvia", "hoff.ru"
            ),
            // кафе/рестораны
            listOf(
                "kafe", "restoran", "stolovaya", "fastfud", "burger",
                "pizza", "sushi", "roll", "pitsseriya", "kofeynya",
                "konditerskaya", "vypechka", "khleb", "bulka", "kruassan",
                "pirozhok", "pirog", "tort", "cheesecake", "desert",
                "morozhenoe", "smuzi", "limonad", "energetik", "pivo",
                "vino", "vodka", "konyak", "viski", "rom", "dzhin",
                "shampanskoye", "alkogol", "bar", "pab", "kalyan", "veyp",
                "sigarety", "tabak", "kalyannaya"
            ),
            // развлечения
            listOf(
                "kino", "teatr", "muzey", "park", "attraktsion", "kvest",
                "bouling", "bilyard", "karaoke", "kontsert", "festival",
                "vystavka", "tsirk", "zoopark", "akvapark", "okeanarium",
                "planetariy", "biblioteka", "knizhnye", "knigi",
                "kanzelyariya", "igrushki", "nastolki", "pazl", "konstruktor",
                "lego", "model", "kollektsionnye", "antikvariat", "vintazh",
                "retro"
            ),
            // одежда/обувь
            listOf(
                "odezhda", "obuv", "kurtka", "palto", "plashch", "sviter",
                "khudi", "futbolka", "rubashka", "bryuki", "dzhinsy",
                "shtany", "yubka", "plate", "kostyum", "galstuk", "remen",
                "poyas", "noski", "belie", "nizhne belie", "kupальnik",
                "sportivnaya", "krossovki", "botinki", "tufli", "sapogi",
                "sandali", "tapochki", "shlepantsy", "shapka", "sharf",
                "perchatki", "varezhki", "kolgotki", "chulki"
            ),
            // связь/интернет
            listOf(
                "mts", "beeline", "megafon", "tele2", "t2", "rostelecom",
                "dom.ru", "internet", "svyaz", "telefon", "smartfon",
                "planshet", "noutbuk", "kompyuter", "pk", "monitor",
                "klaviatura", "mysh", "printer", "skaner", "router", "modem",
                "simkarta", "sim-karta", "tariff", "abonentskaya plata"
            ),
            // подписки/цифровое
            listOf(
                "podpiska", "netflix", "spotify", "youtube", "kinopoisk",
                "ivi", "okko", "vk", "telegram", "steam", "epic games",
                "playstation", "xbox", "nintendo", "app store", "google play",
                "itunes"
            ),
            // доставка/логистика
            listOf(
                "cdek", "pochta rossii", "boxberry", "dpd", "dhl", "ups",
                "fedex", "delivery", "dostavka", "kurier", "samovyvoz",
                "pvz", "punkt vydachi", "punkt vydachi zakazov"
            ),
            // финансы
            listOf(
                "bank", "bankovskie", "kredit", "vklad", "depozit",
                "strakhovanie", "osago", "kasko", "ipotechnyy"
            ),
            // спорт
            listOf(
                "sport", "fitnes", "trenazher", "beg", "velosiped",
                "samokat", "lyzhi", "konki", "shakhmaty", "futbol", "khokkey",
                "basketbol", "voleybol", "tennis", "badminton",
                "nastolny tennis", "plavanie", "yoga", "tantsy",
                "edinoobrazstva"
            ),
            // красота
            listOf(
                "kosmetika", "parfyum", "dukhi", "krem", "shampun", "balzam",
                "maska dlya volos", "kraska dlya volos", "okrashivanie",
                "strizhka", "manikyur", "pedikyur", "salyon", "tatu",
                "permanent", "resnitsy", "brovi", "vosk dlya",
                "vosk dlya depilyatsii"
            ),
            // животные
            listOf(
                "zoomagazin", "zootovary", "korm", "korm dlya",
                "korm dlya koshek", "korm dlya sobak", "korm dlya zhivotnykh"
            ),
            // подарки
            listOf(
                "tsvety", "buket", "podarok", "podarochnaya", "suvenir",
                "magnit", "otkrytka"
            ),
            // сад/огород
            listOf(
                "sad", "ogorod", "rassada", "semena", "udobreniya",
                "gorshok", "kashpo", "sadovyy", "sadovyy inventar"
            ),
            // образование
            listOf("shkola", "uchebnik", "obrazovanie", "ucheb", "knigi")
        )

        private val KEYWORD_GROUPS = listOf(
            KeywordGroup(
                keywords = listOf(
                    "продукт", "супермаркет", "пятерочка", "пятёрочка", "магнит",
                    "перекресток", "перекрёсток", "ашан", "лента", "метро",
                    "вкусвилл", "fix price", "фикс прайс", "красное белое",
                    "бристоль", "okey", "окей", "spar", "спар", "виктория",
                    "доброта", "магнит у дома", "гипер лента",
                    "хлеб", "молоко", "сок", "кофе", "чай", "сахар", "масло",
                    "сыр", "колбаса", "мясо", "рыба", "овощ", "фрукт", "бакалея",
                    "кондитер", "выпечк", "йогурт", "творог", "кефир", "сметана",
                    "яйца", "макарон", "крупа", "рис", "гречк", "соль", "специи",
                    "снеки", "чипсы", "шоколад", "печенье", "конфеты", "сухофрукт",
                    "орехи", "семечки", "попкорн", "вода",
                    "батарейк", "батарейки", "канцеляр",
                    "бумага", "тетрад", "ручк", "карандаш", "мыло", "шампунь",
                    "паста", "зубн", "полотенц", "туалетн", "стиральн", "порошок",
                    "средств", "бытов", "хозтовар", "товары для дома", "дача",
                    "цветы", "горшок", "семена", "удобрени", "инструмент",
                    "крепеж", "саморез", "гвоздь", "шуруп", "краск", "валик",
                    "кисть", "пленка", "скотч", "пакет", "контейнер", "фольга",
                    "пакеты", "салфетки", "бумажные полотенца", "плёнка",
                    "пакеты для", "мусорные пакеты", "пакеты для мусора",
                    "пакеты для хранения", "контейнеры для", "контейнеры для хранения",
                    "контейнеры для еды", "контейнеры для хранения продуктов"
                ),
                categoryHints = listOf(
                    "продукт", "супермаркет", "еда", "бакалея", "продуктов"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "такси", "яндекс такси", "яндекс.такси", "uber", "убер",
                    "киви такси", "ситимобил", "максим такси", "везет",
                    "делимобиль", "газпромнефть", "лукойл", "роснефть",
                    "татнефть", "азс", "заправк", "бензин", "дизель", "топлив",
                    "метро", "мцд", "мцк", "электричк", "аэроэкспресс",
                    "транспортная карта", "тройка", "стрелка", "проездной",
                    "автобус", "троллейбус", "трамвай", "маршрутка", "парковк",
                    "штраф", "дтп", "эвакуатор", "мойка", "автосервис",
                    "шиномонтаж", "автомобиль", "колесо", "шина", "масло моторное",
                    "антифриз", "тосол", "аккумулятор", "акб", "фильтр",
                    "свечи", "ремень", "цепь", "тормоз", "колодки", "диск",
                    "фар", "стекло", "щетк", "омывайк", "антидождь", "воск",
                    "полироль", "детейлинг", "автомойка", "парковочный"
                ),
                categoryHints = listOf(
                    "транспорт", "азс", "такси", "авто", "бензин", "топлив",
                    "парковк", "метро", "проезд"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "жкх", "коммунальн", "квартплат", "аренд", "аренда",
                    "ипотек", "ремонт", "стройматериал", "обои", "плитк",
                    "ламинат", "линолеум", "сантехник", "электрик",
                    "электромонтаж", "окна", "двери", "мебель", "диван",
                    "кровать", "шкаф", "стол", "стул", "комод", "тумба",
                    "полк", "карниз", "шторы", "потолок", "натяжной",
                    "гипсокартон", "профиль", "саморез", "дюбель", "гвоздь",
                    "шуруп", "герметик", "пена монтажная", "клей", "затирк",
                    "смесител", "унитаз", "раковин", "ванна", "душ",
                    "бойлер", "водонагреватель", "счетчик", "счётчик",
                    "электросчетчик", "электросчётчик", "газ", "вода",
                    "отоплен", "канализац", "мусор", "вывоз мусора", "тко",
                    "управляющая компания", "ук", "тсж", "жск", "кооператив",
                    "коммунальные услуги", "коммунальные платежи"
                ),
                categoryHints = listOf(
                    "жкх", "коммунал", "аренд", "ремонт", "жиль", "квартплат",
                    "строй", "дом"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "аптек", "фарма", "медицин", "клиник", "больниц",
                    "стоматолог", "дантист", "врач", "поликлиник", "лаборатор",
                    "анализ", "лекарств", "лекарство", "таблетк", "капсул",
                    "сироп", "мазь", "гель", "спрей", "капли", "витамин",
                    "бады", "бад", "иммунитет", "антибиотик", "обезбол",
                    "жаропонижающ", "противовирус", "противогрибк",
                    "противоаллерг", "антигистамин", "гомеопат", "гомеопатия",
                    "медтехника", "тонометр", "глюкометр", "термометр",
                    "маска", "перчатки", "антисептик", "йод", "зеленка",
                    "перекись", "пластырь", "бинт", "марля", "ватные диски",
                    "ватные палочки", "гигиенические", "прокладки", "тампоны",
                    "подгузник", "салфетки влажные", "салфетки для",
                    "салфетки для лица", "салфетки для тела", "салфетки для рук",
                    "салфетки для интимной", "салфетки для интимной гигиены"
                ),
                categoryHints = listOf(
                    "здоров", "аптек", "медицин", "медикамент", "лекарств"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "wildberries", "вайлдберриз", "ozon", "озон",
                    "яндекс маркет", "яндекс.маркет", "aliexpress",
                    "алиэкспресс", "alibaba", "алibaba", "avito", "авито",
                    "lamoda", "ламода", "citilink", "ситилинк", "dns",
                    "днс", "mvideo", "м.видео", "eldorado", "эльдорадо",
                    "rbt", "рбт", "regard", "регард", "oldi", "олди",
                    "sokolov", "соколов", "leroy merlin", "леруа мерлен",
                    "petrovich", "петрович", "maxidom", "максидом", "hoff",
                    "хофф", "ikea", "икеа", "divan.ru", "диван.ру",
                    "mebelvia", "мебельвиа", "hoff.ru"
                ),
                categoryHints = listOf(
                    "маркетплейс", "покупк", "шопинг", "заказ"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "кафе", "ресторан", "столовая", "фастфуд", "бургер",
                    "пицца", "суши", "ролл", "пиццерия", "кофейня",
                    "кондитерск", "выпечк", "хлеб", "булочк", "круассан",
                    "пирожок", "пирог", "торт", "чизкейк", "десерт",
                    "морожен", "смузи", "лимонад", "энергетик", "пиво",
                    "вино", "водка", "коньяк", "виски", "ром", "джин",
                    "шампанск", "алкогол", "бар", "паб", "кальян",
                    "вейп", "сигарет", "табак", "кальянная"
                ),
                categoryHints = listOf(
                    "кафе", "ресторан", "еда вне дома", "общепит", "кофейн",
                    "фастфуд"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "кино", "театр", "музей", "парк", "аттракцион", "квест",
                    "боулинг", "бильярд", "караоке", "концерт", "фестиваль",
                    "выставк", "цирк", "зоопарк", "аквапарк", "океанариум",
                    "планетарий", "библиотек", "книжн", "книг", "канцеляр",
                    "игрушк", "настолк", "пазл", "конструктор", "lego", "лего",
                    "модель", "коллекцион", "антиквариат", "винтаж", "ретро"
                ),
                categoryHints = listOf(
                    "развлечен", "досуг", "кино", "театр", "музей"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "одежд", "обув", "куртк", "пальто", "плащ", "свитер",
                    "худи", "футболк", "рубашк", "брюк", "джинс", "штан",
                    "юбк", "платье", "костюм", "галстук", "ремень", "пояс",
                    "носк", "белье", "нижнее белье", "купальник", "спортивн",
                    "кроссовк", "ботинк", "туфл", "сапог", "сандал", "тапочк",
                    "шлепанц", "шапк", "шарф", "перчатк", "варежк", "колготк",
                    "чулк"
                ),
                categoryHints = listOf(
                    "одежд", "обув", "гардероб"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "мтс", "билайн", "мегафон", "теле2", "т2", "ростелеком",
                    "дом.ру", "дом ру", "интернет", "связь", "телефон",
                    "смартфон", "планшет", "ноутбук", "компьютер", "пк",
                    "монитор", "клавиатур", "мышь", "принтер", "сканер",
                    "роутер", "модем", "симкарт", "сим-карт", "tariff",
                    "тариф", "абонентск", "абонентская плата"
                ),
                categoryHints = listOf(
                    "связь", "интернет", "телефон", "коммуникац"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "подписк", "netflix", "нетфликс", "spotify", "спотифай",
                    "youtube", "ютуб", "кинопоиск", "иви", "okko", "окко",
                    "vk", "вк", "telegram", "телеграм", "steam", "стим",
                    "epic games", "epic", "playstation", "плейстейшн",
                    "xbox", "иксбокс", "nintendo", "нинтендо", "app store",
                    "google play", "гугл плей", "itunes", "итюнс"
                ),
                categoryHints = listOf(
                    "подписк", "цифров", "сервис"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "cdek", "сдэк", "почта россии", "boxberry", "боксберри",
                    "dpd", "дпд", "dhl", "дхл", "ups", "юпс", "fedex",
                    "федекс", "delivery", "доставк", "курьер", "самовывоз",
                    "пвз", "пункт выдачи", "пункт выдачи заказов"
                ),
                categoryHints = listOf(
                    "доставк", "логистик", "почт"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "банк", "банковск", "кредит", "вклад", "депозит",
                    "страхов", "страхование", "осаго", "каско", "ипотечн"
                ),
                categoryHints = listOf(
                    "финанс", "банк", "кредит", "страхов"
                )
            ),
            KeywordGroup(
                keywords = listOf(
                    "спорт", "фитнес", "тренажер", "бег", "велосипед",
                    "самокат", "лыжи", "коньки", "шахмат", "футбол", "хоккей",
                    "баскетбол", "волейбол", "теннис", "бадминтон",
                    "настольный теннис", "плавание", "йога", "танцы",
                    "единоборств", "единоборства"
                ),
                categoryHints = listOf("спорт", "фитнес")
            ),
            KeywordGroup(
                keywords = listOf(
                    "косметик", "парфюм", "духи", "крем", "шампунь",
                    "бальзам", "маска для волос", "краска для волос",
                    "окрашиван", "стрижк", "маникюр", "педикюр", "солярий",
                    "тату", "перманент", "ресниц", "брови", "воск для",
                    "воск для депиляции"
                ),
                categoryHints = listOf("красот", "парфюм", "уход")
            ),
            KeywordGroup(
                keywords = listOf(
                    "зоомагазин", "зоотовар", "корм", "корм для",
                    "корм для кошек", "корм для собак", "корм для животных"
                ),
                categoryHints = listOf("животн", "зоотовар", "питомц")
            ),
            KeywordGroup(
                keywords = listOf(
                    "цветы", "букет", "подарок", "подарочная", "сувенир",
                    "магнит", "открытк", "открытка"
                ),
                categoryHints = listOf("подарок", "подарки", "сувенир")
            ),
            KeywordGroup(
                keywords = listOf(
                    "сад", "огород", "рассад", "семена", "удобрени",
                    "горшок", "кашпо", "садовый", "садовый инвентарь"
                ),
                categoryHints = listOf("сад", "огород", "дач")
            ),
            KeywordGroup(
                keywords = listOf(
                    "школ", "учебник", "образован", "учеб", "книг"
                ),
                categoryHints = listOf("образован", "учеб", "книг")
            )
        )
    }
}
