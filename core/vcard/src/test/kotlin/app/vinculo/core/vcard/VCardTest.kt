package app.vinculo.core.vcard

import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.PhotoChange
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardTest {

    @Test fun idaYVuelta() {
        val original = ContactDraft(
            given = "José", family = "Pérez; Hijo", nickname = "Pepe", company = "Aether, S.A.", title = "Jefe",
            phones = listOf(DraftField("+504 9988-7766", FieldLabel.Mobile), DraftField("2233-4455", FieldLabel.Work)),
            emails = listOf(DraftField("jose@ejemplo.hn", FieldLabel.Home)),
            addresses = listOf(DraftField("Col. Palmira, Tegucigalpa", FieldLabel.Home)),
            websites = listOf(DraftField("https://ejemplo.hn")),
            events = listOf(DraftField("1990-05-12", FieldLabel.Birthday), DraftField("--06-01", FieldLabel.Anniversary)),
            note = "Línea 1\nLínea 2 con acentos: ñáéíóú " + "x".repeat(100),
            photoChange = PhotoChange.Set(byteArrayOf(1, 2, 3, 4, 5)),
        )
        val text = VCardWriter.write(listOf(original))
        text.split("\r\n").forEach { assertTrue("línea larga: $it", it.toByteArray().size <= 75) }

        val parsed = VCardParser.parse(text).single()
        assertEquals("José", parsed.given)
        assertEquals("Pérez; Hijo", parsed.family)
        assertEquals("Pepe", parsed.nickname)
        assertEquals("Aether, S.A.", parsed.company)
        assertEquals(original.phones.map { it.value to it.label }, parsed.phones.map { it.value to it.label })
        assertEquals(original.emails.map { it.value to it.label }, parsed.emails.map { it.value to it.label })
        assertEquals("Col. Palmira, Tegucigalpa", parsed.addresses.single().value)
        assertEquals(original.events.map { it.value to it.label }, parsed.events.map { it.value to it.label })
        assertEquals(original.note, parsed.note)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), (parsed.photoChange as PhotoChange.Set).jpeg)
    }

    @Test fun vcard21ConQuotedPrintable() {
        val text = """
            BEGIN:VCARD
            VERSION:2.1
            N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:L=C3=B3pez;Mar=C3=ADa;;;
            TEL;CELL;PREF:99887766
            TEL;HOME:22334455
            END:VCARD
        """.trimIndent()
        val c = VCardParser.parse(text).single()
        assertEquals("María", c.given)
        assertEquals("López", c.family)
        assertEquals(listOf(FieldLabel.Mobile, FieldLabel.Home), c.phones.map { it.label })
    }

    @Test fun vcard40SoloFnYGrupos() {
        val text = "BEGIN:VCARD\nVERSION:4.0\nFN:Tienda Central\nitem1.EMAIL;TYPE=work:ventas@tienda.hn\nBDAY:--0315\nEND:VCARD\n" +
            "BEGIN:VCARD\nVERSION:4.0\nEND:VCARD\n"
        val list = VCardParser.parse(text)
        assertEquals(1, list.size) // la tarjeta vacía se descarta
        assertEquals("Tienda Central", list[0].given)
        assertEquals(FieldLabel.Work, list[0].emails.single().label)
        assertEquals("--03-15", list[0].events.single().value)
    }
}
