package com.offlinecurrencyconverter.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TypedIntoTest {
    @Test fun appendedDigitIsTheNewValue() = assertEquals("5", typedInto("92.37", "92.375"))
    @Test fun digitInTheMiddleIsTheNewValue() = assertEquals("5", typedInto("92.37", "925.37"))
    @Test fun replacedSelectionIsTheNewValue() = assertEquals("5", typedInto("92.37", "5"))
    @Test fun deletionClearsTheValue() = assertEquals("", typedInto("92.37", "92.3"))
    @Test fun repeatedDigitIsFound() = assertEquals("7", typedInto("92.37", "92.377"))
}
