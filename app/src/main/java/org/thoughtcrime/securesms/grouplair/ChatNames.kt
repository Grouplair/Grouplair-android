package org.thoughtcrime.securesms.grouplair

import org.session.libsession.utilities.Address
import org.session.libsession.utilities.recipients.Recipient
import org.session.libsession.utilities.recipients.RecipientData

/** Whether this chat can show the name of [person] above messages (so it has to redraw when that name changes). */
fun Recipient.showsNamesOf(person: Address): Boolean = when (val d = data) {
    is RecipientData.Group -> d.members.any { it.address == person }
    is RecipientData.Community -> person is Address.Standard || person is Address.Blinded
    else -> false
}
