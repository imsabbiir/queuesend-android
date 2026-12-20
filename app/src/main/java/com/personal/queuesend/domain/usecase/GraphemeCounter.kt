package com.personal.queuesend.domain.usecase

import java.text.BreakIterator
import java.util.Locale

object GraphemeCounter {
    fun count(text: String): Int {
        if (text.isEmpty()) return 0
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(text)
        var count = 0
        while (iterator.next() != BreakIterator.DONE) {
            count++
        }
        return count
    }
}
