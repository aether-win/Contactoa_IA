package app.vinculo.core.vcard

import app.vinculo.core.model.ContactDraft
import app.vinculo.core.model.DraftField
import app.vinculo.core.model.FieldLabel
import app.vinculo.core.model.PhotoChange
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos límite del lector/escritor vCard 2.1, 3.0 y 4.0. */
class VCardLimitesTest {

    @Test fun archivoConBomUtf8NoPierdeElPrimerContacto() {
        val text = "﻿BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Primera\r\nEND:VCARD\r\nBEGIN:VCARD\r\nVERSION:3.0\r\nFN:Segunda\r\nEND:VCARD\r\n"
        assertEquals(listOf("Primera", "Segunda"), VCardParser.parse(text).map { it.given })
    }

    @Test fun lineasPlegadasConEspacioOTabulador() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Ana\r\nNOTE:primera parte\r\n  segunda\r\n\tparte\r\nEND:VCARD\r\n"
        assertEquals("primera parte segundaparte", VCardParser.parse(text).single().note)
    }

    @Test fun escapesDeVersion3() {
        val text = "BEGIN:VCARD\nVERSION:3.0\nN:Pérez\\; López;Ana\\, María;;;\nFN:x\nNOTE:a\\\\b\\nc\\,d\\;e\nEND:VCARD"
        val c = VCardParser.parse(text).single()
        assertEquals("Pérez; López", c.family)
        assertEquals("Ana, María", c.given)
        assertEquals("a\\b\nc,d;e", c.note)
    }

    @Test fun quotedPrintableIso88591ConSaltoSuave() {
        val text = "BEGIN:VCARD\r\nVERSION:2.1\r\nN;CHARSET=ISO-8859-1;ENCODING=QUOTED-PRINTABLE:Cami=F3n;Jos=\r\n=E9;;;\r\nEND:VCARD\r\n"
        val c = VCardParser.parse(text).single()
        assertEquals("Camión", c.family)
        assertEquals("José", c.given)
    }

    @Test fun camposMultiplesYTiposEnMinusculasOEntreComillas() {
        val text = """
            BEGIN:VCARD
            VERSION:4.0
            FN:Multi
            TEL;type=cell:111
            TEL;TYPE="work,voice":222
            TEL;VALUE=uri;TYPE=home:tel:+504-3333
            TEL;TYPE=fax:444
            EMAIL;TYPE=home:a@x.hn
            EMAIL:b@x.hn
            item2.TEL;TYPE=X-Abuela:555
            END:VCARD
        """.trimIndent()
        val c = VCardParser.parse(text).single()
        assertEquals(listOf("111", "222", "+504-3333", "444", "555"), c.phones.map { it.value })
        assertEquals(
            listOf(FieldLabel.Mobile, FieldLabel.Work, FieldLabel.Home, FieldLabel.Fax, FieldLabel.Custom("Abuela")),
            c.phones.map { it.label },
        )
        assertEquals(listOf(FieldLabel.Home, FieldLabel.Other), c.emails.map { it.label })
    }

    @Test fun entradasInvalidasNoFallan() {
        assertTrue(VCardParser.parse("").isEmpty())
        assertTrue(VCardParser.parse("esto no es una vcard\n:::\n;;;").isEmpty())
        assertTrue(VCardParser.parse("END:VCARD\nFN:Suelto\n").isEmpty())
        // Tarjeta sin END: se descarta en lugar de mezclarse con la siguiente.
        assertTrue(VCardParser.parse("BEGIN:VCARD\nFN:Sin cierre\n").isEmpty())
        // Binario cualquiera.
        assertTrue(VCardParser.parse(String(ByteArray(500) { (it * 7).toByte() }, Charsets.ISO_8859_1)).isEmpty())
    }

    @Test fun tarjetaSinCierreNoContaminaLaSiguiente() {
        val text = "BEGIN:VCARD\nFN:Rota\nTEL:111\nBEGIN:VCARD\nFN:Buena\nTEL:222\nEND:VCARD\n"
        val list = VCardParser.parse(text)
        assertEquals(listOf("Buena"), list.map { it.given })
        assertEquals(listOf("222"), list.single().phones.map { it.value })
    }

    @Test fun fotoEnDataUriYFotoRemotaIgnorada() {
        val text = "BEGIN:VCARD\nVERSION:4.0\nFN:Foto\nPHOTO:data:image/jpeg;base64,AQIDBA==\nEND:VCARD\n" +
            "BEGIN:VCARD\nVERSION:4.0\nFN:Remota\nPHOTO:https://ejemplo.hn/foto.jpg\nEND:VCARD\n"
        val list = VCardParser.parse(text)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), (list[0].photoChange as PhotoChange.Set).jpeg)
        assertTrue(list[1].photoChange !is PhotoChange.Set) // la app no usa Internet: no se descarga
    }

    @Test fun fechasEnVariosFormatos() {
        assertEquals("1990-05-12", VCardParser.normalizeDate("19900512"))
        assertEquals("1990-05-12", VCardParser.normalizeDate("1990-05-12T10:00:00Z"))
        assertEquals("--05-12", VCardParser.normalizeDate("--0512"))
        assertEquals(null, VCardParser.normalizeDate("mañana"))
        assertEquals(null, VCardParser.normalizeDate(""))
    }

    @Test fun plegadoNoParteEmojisNiTildes() {
        val note = "😀ñ".repeat(60)
        val text = VCardWriter.write(listOf(ContactDraft(given = "Emoji", note = note)))
        text.split("\r\n").forEach { assertTrue("línea larga", it.toByteArray().size <= 75) }
        assertEquals(note, VCardParser.parse(text).single().note)
    }

    @Test fun idaYVueltaDeMuchosContactos() {
        val originals = (1..1_000).map { i ->
            ContactDraft(
                given = "Persona $i ñ",
                family = "Apellido;$i",
                phones = listOf(DraftField("+504 9${i.toString().padStart(7, '0')}", FieldLabel.Mobile)),
                emails = listOf(DraftField("p$i@ejemplo.hn", FieldLabel.Work)),
            )
        }
        val parsed = VCardParser.parse(VCardWriter.write(originals))
        assertEquals(1_000, parsed.size)
        assertEquals(originals.map { it.given to it.family }, parsed.map { it.given to it.family })
        assertEquals(originals.map { it.phones.single().value }, parsed.map { it.phones.single().value })
    }

    @Test fun escritorEscapaCaracteresEspeciales() {
        assertEquals("a\\;b\\,c\\\\d\\ne", VCardWriter.escape("a;b,c\\d\r\ne"))
    }
}
