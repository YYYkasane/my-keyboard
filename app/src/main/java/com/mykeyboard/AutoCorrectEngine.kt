package com.mykeyboard

import android.content.Context
import kotlin.math.abs
import kotlin.math.hypot

object AutoCorrectEngine {

    private val userWords = mutableSetOf<String>()

    private val ruLayout = listOf(
        "йцукенгшщзхъ",
        "фывапролджэ",
        "ячсмитьбю"
    )
    private val enLayout = listOf(
        "qwertyuiop",
        "asdfghjkl",
        "zxcvbnm"
    )

    private val ruWords = (
        "он она оно они мы вы ты я на не ни по за от до из во со ко об ну же бы ли то те та ту им их ее ей " +
        "да нет но или при без под над про для как так вот все всё еще ещё уже кто что где куда тут там " +
        "привет пока спасибо пожалуйста хорошо хороший хорошая хорошие нормально нормальный нормальная нормальные " +
        "отлично супер круто класс понятно ясно ладно давай сегодня завтра вчера сейчас потом когда почему зачем " +
        "потому который которая которые человек люди время деньги работа школа урок уроки домашка телефон компьютер " +
        "клавиатура клавиатуры настройки анимация анимации красиво красивый красивая красивые сделать сделай делать " +
        "добавить добавь нужно можно нельзя просто очень только всегда никогда может быть будет знаю знать думаю " +
        "думать хочу хотеть надо помочь помоги смотреть писать играть цвет цвета кнопка кнопки экран язык звук " +
        "шрифт шрифты тема темы фото картинка быстро быстрее удалить удаление текст слово слова правильно неправильно " +
        "примерно больше меньше шире выше ниже вибрация эффект эффекты эффектами радужный пробел автоисправление " +
        "исправление работает работать работающий ребята друг друзья мама папа брат сестра учитель классный крутой " +
        "новый старый большой маленький дорогие дорогой дорогая дела дело делаешь делаете занимаетесь занимаешься " +
        "смотришь пишешь играешь идешь пойдешь придешь скажи скажешь можешь хочешь знаешь думаешь любишь видишь " +
        "слышишь понимаешь приветствую здравствуйте доброе добрый добрая утро день вечер ночь спокойной удачи успехов " +
        "вопрос ответ задача пример решение чертеж математика алгебра геометрия физика химия русский английский " +
        "история биология география информатика код программа скрипт игра игры видео ролик канал ютуб телеграм " +
        "сообщение чат группа бот сервер интернет вайфай батарея зарядка память файл файлы папка скачать установить " +
        "обновить версия ошибка проблема починить исправить убрать поменять изменить выбрать включить выключить " +
        "открыть закрыть начать закончить продолжить проверить показать рассказать конечно наверное возможно " +
        "обязательно точно реально серьезно честно правда вообще короче типа кстати например именно особенно почти " +
        "совсем слишком немного много мало пару несколько каждый любой другой другими другая другое такой какая " +
        "какое какие какой этот эта это эти тот здесь везде нигде откуда сюда туда обратно вперед назад " +
        "вверх вниз налево направо рядом около после перед через между против вместе вместо кроме ради возле внутри " +
        "снаружи вокруг слайд свайп линия буква буквы градиент волна волну меню стиль стильно дорого аккуратно " +
        "процент знак знаки самый самая самое самые обычный обычная обычное обычные обыкновенный системный системные " +
        "системных функция функцию использовать чтобы блин мог могу буду стал стать есть было были дом год мир час " +
        "раз два три четыре пять шесть семь восемь девять десять кот пес чай еда вода рука нога глаз"
    ).split(" ").toSet()

    private val enWords = (
        "he she it we you me my us is am are be do go no so to in on at by of or as if up an ok hi " +
        "the and for not but all can had her was one our out day get has him his how man new now old see two way who " +
        "hello hey bye goodbye thanks thank please sorry good great awesome perfect nice cool fine okay " +
        "morning afternoon evening night today tomorrow yesterday later soon always never sometimes maybe " +
        "because before after while until since about above below between under over through into from with " +
        "without friend friends student students teacher school class homework work time money life world " +
        "phone computer keyboard settings theme themes color colors font fonts style animation rainbow music " +
        "video game games code coding script app file folder download install update version error bug fix " +
        "problem help make create change edit delete remove clear space language english russian faster slower " +
        "wider bigger smaller better best worse worst more less very really much many some every each other " +
        "another same different right wrong true false yes yeah nope sure probably actually literally " +
        "seriously honestly think know want need like love hate feel look watch hear listen speak talk " +
        "write read type send give take come going gone doing done making working playing watching writing " +
        "typing looking trying using having being swipe slide wave gradient luxury vip menu system normal"
    ).split(" ").toSet()

    private val ruEndings = listOf(
        "ые", "ие", "ой", "ая", "ое", "ее", "ом", "ем", "ам", "ям", "ами", "ями",
        "ах", "ях", "ов", "ев", "ей", "ую", "юю", "ого", "его", "ому", "ему", "ым", "им"
    )

    fun loadUserDict(context: Context) {
        val saved = context.getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
            .getStringSet("user_dict", emptySet()) ?: emptySet()
        userWords.clear()
        userWords.addAll(saved)
    }

    fun learnWord(context: Context, word: String) {
        val clean = word.trim().lowercase()
        if (clean.length < 2) return
        userWords.add(clean)
        context.getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
            .edit().putStringSet("user_dict", userWords.toSet()).apply()
    }

    fun isStretchedWord(word: String): Boolean {
        if (word.length < 3) return false
        val lower = word.lowercase()
        var run = 1
        for (i in 1 until lower.length) {
            if (lower[i] == lower[i - 1]) {
                run++
                if (run >= 3) return true
            } else run = 1
        }
        return false
    }

    private fun looksLikeValidForm(lower: String, isRussian: Boolean): Boolean {
        if (!isRussian || lower.length < 5) return false
        if (!ruEndings.any { lower.endsWith(it) }) return false
        val stem = lower.substring(0, lower.length - 2)
        return stem.length >= 4 && ruWords.any { it.startsWith(stem) }
    }

    private fun keyDist(c1: Char, c2: Char, isRussian: Boolean): Float {
        if (c1 == c2) return 0f
        val layout = if (isRussian) ruLayout else enLayout
        var r1 = -1; var x1 = -1; var r2 = -1; var x2 = -1
        for (r in layout.indices) {
            val i1 = layout[r].indexOf(c1)
            if (i1 >= 0) { r1 = r; x1 = i1 }
            val i2 = layout[r].indexOf(c2)
            if (i2 >= 0) { r2 = r; x2 = i2 }
        }
        if (r1 < 0 || r2 < 0) return 1.0f
        val d = hypot((r1 - r2).toDouble(), (x1 - x2).toDouble()).toFloat()
        return if (d <= 1.5f) 0.45f else 1.0f
    }

    private fun weightedDistance(a: String, b: String, isRussian: Boolean): Float {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { FloatArray(n + 1) }
        for (i in 0..m) dp[i][0] = i.toFloat()
        for (j in 0..n) dp[0][j] = j.toFloat()
        for (i in 1..m) {
            for (j in 1..n) {
                val subCost = keyDist(a[i - 1], b[j - 1], isRussian)
                var best = minOf(dp[i - 1][j] + 0.9f, dp[i][j - 1] + 0.9f, dp[i - 1][j - 1] + subCost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = minOf(best, dp[i - 2][j - 2] + 0.6f)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    fun autoCorrect(word: String, isRussian: Boolean): String? {
        if (word.length < 3 || isStretchedWord(word)) return null
        val lower = word.lowercase()
        val dict = if (isRussian) ruWords else enWords
        if (dict.contains(lower) || userWords.contains(lower) || looksLikeValidForm(lower, isRussian)) return null

        val maxCost = when {
            lower.length <= 4 -> 1.0f
            lower.length <= 7 -> 1.6f
            else -> 2.1f
        }

        var bestWord: String? = null
        var bestScore = maxCost + 0.01f

        for (candidate in dict) {
            if (abs(candidate.length - lower.length) > 2) continue
            val score = weightedDistance(lower, candidate, isRussian)
            if (score < bestScore) {
                bestScore = score
                bestWord = candidate
            }
        }
        return bestWord
    }

    fun suggest(word: String, isRussian: Boolean): List<String> {
        if (word.length < 2 || isStretchedWord(word)) return emptyList()
        val lower = word.lowercase()
        val dict = if (isRussian) ruWords else enWords
        val out = mutableListOf<String>()

        if (!dict.contains(lower) && !userWords.contains(lower) && !looksLikeValidForm(lower, isRussian)) {
            autoCorrect(lower, isRussian)?.let { out.add(it) }
        }

        for (w in userWords) {
            if (w.startsWith(lower) && w != lower && !out.contains(w)) {
                out.add(w)
                if (out.size >= 3) return out
            }
        }
        for (w in dict) {
            if (w.startsWith(lower) && w != lower && !out.contains(w)) {
                out.add(w)
                if (out.size >= 3) break
            }
        }
        return out.take(3)
    }

    fun matchSwipe(rawPath: String, isRussian: Boolean): List<String> {
        if (rawPath.length < 2) return emptyList()
        val path = rawPath.lowercase()
        val first = path.first()
        val last = path.last()
        val dict = (if (isRussian) ruWords else enWords) + userWords

        val scored = mutableListOf<Pair<String, Float>>()
        for (word in dict) {
            if (word.length < 2) continue
            val startDist = keyDist(word.first(), first, isRussian)
            val endDist = keyDist(word.last(), last, isRussian)
            if (startDist > 0.5f || endDist > 0.5f) continue

            val score = swipeMatchScore(word, path, isRussian)
            if (score < 99f) {
                val total = score + startDist * 1.2f + endDist * 1.2f + abs(path.length - word.length) * 0.25f
                scored.add(word to total)
            }
        }
        return scored.sortedBy { it.second }.map { it.first }.distinct().take(3)
    }

    private fun swipeMatchScore(word: String, path: String, isRussian: Boolean): Float {
        var pi = 0
        var penalty = 0f
        var missed = 0
        val maxMissed = if (word.length >= 5) 1 else 0

        for (wi in word.indices) {
            val target = word[wi]
            var foundIdx = -1
            var bestD = 1.0f

            for (j in pi until path.length) {
                val d = keyDist(target, path[j], isRussian)
                if (d == 0f) {
                    foundIdx = j
                    bestD = 0f
                    break
                } else if (d < 0.5f && foundIdx == -1) {
                    foundIdx = j
                    bestD = d
                }
            }

            if (foundIdx != -1) {
                penalty += bestD
                pi = foundIdx + 1
            } else {
                missed++
                if (missed > maxMissed) return 100f
                penalty += 1.5f
            }
        }
        return penalty
    }
}
