package com.rbentregas.scanner

import java.text.Normalizer

data class Parcel(val id: String, val recipient: String, val street: String, val cep: String, val city: String) {
    val address: String get() = "$street, $city, PR, $cep"
    val houseNumber: String? get() = Regex("(?:,|\\s)\\s*(\\d{1,6})\\b").find(street)?.groupValues?.get(1)
}

/** Conservative parser for the printed upper portion of a Boticário/Pizzattolog label.
 * Missing or ambiguous data must cause a retry, never a guessed delivery address.
 */
object LabelParser {
    private val zip = Regex("\\b(\\d{5})[\\s.-]?(\\d{3})\\b")
    private val idLine = Regex("^\\s*(\\d{7,10})\\s*(?:\\d|\\d/\\d)?\\s*$")
    private val streetStart = Regex("^(RUA|R\\.?|AVENIDA|AV\\.?|TRAVESSA|ESTRADA|RODOVIA|ALAMEDA|PRACA|PCA\\.?)\\s", RegexOption.IGNORE_CASE)
    private val streetNumber = Regex("(?:,|\\s)\\s*\\d{1,6}\\b")

    private fun canonical(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").uppercase().replace(Regex("\\s+"), " ").trim()

    fun parse(raw: String): Parcel? {
        val lines = raw.lines().map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }
        val cepIndex = lines.indexOfFirst { zip.containsMatchIn(it) }
        if (cepIndex < 1) return null
        val idIndex = (0 until cepIndex).lastOrNull { idLine.matches(lines[it]) } ?: return null
        val id = idLine.find(lines[idIndex])?.groupValues?.get(1) ?: return null
        val cepMatch = zip.find(lines[cepIndex]) ?: return null
        val cep = cepMatch.groupValues[1] + "-" + cepMatch.groupValues[2]
        val cityText = canonical(lines[cepIndex].substring(cepMatch.range.last + 1))
        val cityMatch = Regex("^([A-Z ]{4,})\\s*/\\s*PR\\b").find(cityText) ?: return null
        val city = cityMatch.groupValues[1].trim().lowercase().split(' ').joinToString(" ") { it.replaceFirstChar(Char::titlecase) }
        val recipient = lines.subList(idIndex + 1, cepIndex).firstOrNull {
            val s = canonical(it)
            s.count(Char::isLetter) >= 5 && !s.contains("BOTICARIO") && !s.contains("CWB")
        } ?: return null
        val street = lines.drop(cepIndex + 1).take(3).firstOrNull {
            val s = canonical(it)
            streetStart.containsMatchIn(s) && streetNumber.containsMatchIn(s)
        } ?: return null
        return Parcel(id, recipient, street, cep, city)
    }
}
