package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NameFilterTest {
    private fun names(key: String) = NameFilter.rules.getValue(key).jsonArray.map { it.jsonPrimitive.content }

    @Test fun forbiddenNames() = assertEquals(emptyList<String>(), names("blocked").filter { NameFilter.blocked(it) == null })
    @Test fun allowedNames() = assertEquals(emptyList<String>(), names("allowed").filter { NameFilter.blocked(it) != null })
    @Test fun formRefusesForbiddenNames() = assertFalse(CreateGroupForm.canCreate("No limits", "A long description", publish = true))
}
