package com.mykeyboard

import kotlin.math.abs

object AutoCorrectEngine {

    private val ruWords = (
        "привет пока спасибо пожалуйста хорошо нормально отлично супер круто класс понятно ясно ладно давай " +
        "сегодня завтра вчера сейчас потом когда почему зачем потому который которая которые человек люди " +
        "время деньги работа школа урок уроки домашка телефон компьютер клавиатура клавиатуры настройки " +
        "анимация анимации красиво красивый сделать сделай делать добавить добавь нужно можно нельзя просто " +
        "очень только всегда никогда может быть будет знаю знать думаю думать хочу хотеть надо помочь помоги " +
        "смотреть писать играть цвет цвета кнопка кнопки экран язык звук шрифт шрифты тема темы фото картинка " +
        "быстро быстрее удалить удаление текст слово слова правильно неправильно примерно больше меньше шире " +
        "выше ниже вибрация эффект эффекты радужный пробел автоисправление исправление работает работать " +
        "ребята друг друзья мама папа брат сестра учитель классный крутой новый старый большой маленький " +
        "дорогие дорогой дорогая дела дело делаешь делаете занимаетесь занимаешься смотришь пишешь играешь " +
        "идешь пойдешь придешь скажи скажешь можешь хочешь знаешь думаешь любишь видишь слышишь понимаешь " +
        "приветствую здравствуйте доброе добрый добрая утро день вечер ночь спокойной удачи успехов " +
        "вопрос ответ задача пример решение чертеж математика алгебра геометрия физика химия русский английский " +
        "история биология география информатика код программа скрипт игра игры видео ролик канал ютуб телеграм " +
        "сообщение чат группа бот сервер интернет вайфай батарея зарядка память файл файлы папка скачать " +
        "установить обновить версия ошибка проблема починить исправить убрать поменять изменить выбрать " +
        "включить выключить открыть закрыть начать закончить продолжить проверить показать рассказать " +
        "конечно наверное возможно обязательно точно реально серьезно честно правда вообще короче типа " +
        "кстати например именно особенно почти совсем слишком немного много мало пару несколько каждый " +
        "любой другой такой какая какое какие какой этот эта это эти тот там тут здесь везде нигде " +
        "куда откуда сюда туда обратно вперед назад вверх вниз налево направо рядом около после перед " +
        "через между против вместе вместо кроме ради около возле внутри снаружи вокруг"
    ).split(" ").toSet()

    private val enWords = (
        "hello hi hey bye goodbye thanks thank please sorry good great awesome perfect nice cool fine okay " +
        "morning afternoon evening night today tomorrow yesterday now later soon always never sometimes maybe " +
        "because before after while until since about above below between under over through into from with " +
        "without friend friends student students teacher school class homework work time money life world " +
        "phone computer keyboard settings theme themes color colors font fonts style animation rainbow music " +
        "video game games code coding script app file folder download install update version error bug fix " +
        "problem help please make create change edit delete remove clear space language english russian " +
        "faster slower wider bigger smaller better best worse worst more less very really much many some " +
        "every each other another same different new old right wrong true false yes yeah nope sure probably " +
        "actually literally seriously honestly think know want need like love hate feel look see watch hear " +
        "listen speak talk write read type send get give take come going gone doing done making working " +
        "playing watching writing typing looking trying using having being"
    ).split(" ").toSet()

    private val directTypos = mapOf(
        "привте" to "привет", "привеи" to "привет", "превет" to "привет", "привт" to "привет", "прмет" to "привет",
        "дорргие" to "дорогие", "дарагие" to "дорогие", "спс" to "спасибо", "пасиба" to "спасибо",
        "спасиба" to "спасибо", "спосибо" to "спасибо", "што" to "что", "щас" to "сейчас", "сичас" to "сейчас",
        "сейчс" to "сейчас", "хорашо" to "хорошо", "харашо" to "хорошо", "пака" to "пока", "кагда" to "когда",
        "патом" to "потом", "патому" to "потому", "севодня" to "сегодня", "завтро" to "завтра",
        "вчира" to "вчера", "клавиотура" to "клавиатура", "тилефон" to "телефон", "щрифты" to "шрифты",
        "кнорки" to "кнопки", "примпрно" to "примерно", "правельно" to "правильно", "работат" to "работает",
        "morninf" to "morning", "mornig" to "morning", "teh" to "the", "helo" to "hello", "thx" to "thanks",
        "pls" to "please", "becouse" to "because", "frend" to "friend", "recieve" to "receive",
        "studnets" to "students", "keybord" to "keyboard", "wrold" to "world"
    )

    fun isStretchedWord(word: String): Boolean {
        if (word.length < 3) return false
        val lower = word.lowercase()
        if (lower.length >= 4 && lower[lower.length - 1] == lower[lower.length - 2]) return true
        var run = 1
        for (i in 1 until lower.length) {
            if (lower[i] == lower[i - 1]) {
                run++
                if (run >= 3) return true
            } else run = 1
        }
        return false
    }

    fun autoCorrect(word: String, isRussian: Boolean): String? {
        if (word.length < 2 || isStretchedWord(word)) return null
        val lower = word.lowercase()
        directTypos[lower]?.let { return it }

        val dict = if (isRussian) ruWords else enWords
        if (dict.contains(lower)) return null
        if (lower.length < 3) return null

        var best: String? = null
        var bestDist = 3
        val maxAllowed = if (lower.length >= 5) 2 else 1

        for (candidate in dict) {
            if (abs(candidate.length - lower.length) > maxAllowed) continue
            val d = levenshtein(lower, candidate)
            if (d in 1 until bestDist) {
                bestDist = d
                best = candidate
                if (d == 1) break
            }
        }
        return if (bestDist <= maxAllowed) best else null
    }

    fun suggest(word: String, isRussian: Boolean): List<String> {
        if (word.length < 2 || isStretchedWord(word)) return emptyList()
        val lower = word.lowercase()
        val out = mutableListOf<String>()

        directTypos[lower]?.let { out.add(it) }
        val dict = if (isRussian) ruWords else enWords

        if (!dict.contains(lower)) {
            autoCorrect(lower, isRussian)?.let { if (!out.contains(it)) out.add(it) }
        }

        for (w in dict) {
            if (w.startsWith(lower) && w != lower && !out.contains(w)) {
                out.add(w)
                if (out.size >= 3) break
            }
        }
        return out.take(3)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
