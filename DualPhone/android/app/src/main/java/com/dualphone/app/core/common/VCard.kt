package com.dualphone.app.core.common

object VCard {
    fun write(details: ContactDetails): String = buildString {
        append("BEGIN:VCARD\r\n")
        append("VERSION:3.0\r\n")
        val given = details.summary.givenName
        val family = details.summary.familyName
        val middle = details.middleName
        append("N:").append(escape(family)).append(';').append(escape(given)).append(';')
            .append(escape(middle)).append(';').append(escape(details.prefix)).append(';')
            .append(escape(details.suffix)).append("\r\n")
        val fn = details.summary.displayName.ifBlank {
            formatDisplayName(given, middle, family, "", NameOrder.GIVEN_FIRST)
        }
        append("FN:").append(escape(fn)).append("\r\n")
        if (details.nickname.isNotBlank()) append("NICKNAME:").append(escape(details.nickname)).append("\r\n")
        if (details.summary.organization.isNotBlank() || details.jobTitle.isNotBlank()) {
            append("ORG:").append(escape(details.summary.organization)).append("\r\n")
            if (details.jobTitle.isNotBlank()) append("TITLE:").append(escape(details.jobTitle)).append("\r\n")
        }
        details.phones.forEach { phone ->
            append("TEL;TYPE=").append(phoneType(phone.type)).append(':').append(escape(phone.value)).append("\r\n")
        }
        details.emails.forEach { email ->
            append("EMAIL;TYPE=").append(emailType(email.type)).append(':').append(escape(email.value)).append("\r\n")
        }
        details.addresses.forEach { address ->
            val formatted = address.formatted.ifBlank {
                listOf(address.street, address.city, address.region, address.postcode, address.country)
                    .filter { it.isNotBlank() }.joinToString(", ")
            }
            if (formatted.isNotBlank()) {
                append("ADR;TYPE=").append(if (address.type == 2) "WORK" else "HOME")
                    .append(":;;").append(escape(address.street)).append(';')
                    .append(escape(address.city)).append(';').append(escape(address.region)).append(';')
                    .append(escape(address.postcode)).append(';').append(escape(address.country))
                    .append("\r\n")
            }
        }
        details.websites.forEach { append("URL:").append(escape(it)).append("\r\n") }
        if (details.birthday.isNotBlank()) append("BDAY:").append(escape(details.birthday)).append("\r\n")
        if (details.notes.isNotBlank()) append("NOTE:").append(escape(details.notes)).append("\r\n")
        append("END:VCARD\r\n")
    }

    fun parse(raw: String): List<ContactDraft> {
        val unfolded = unfold(raw)
        val cards = mutableListOf<ContactDraft>()
        var current: MutableCard? = null
        unfolded.lineSequence().forEach { lineRaw ->
            val line = lineRaw.trim()
            if (line.equals("BEGIN:VCARD", true)) {
                current = MutableCard()
            } else if (line.equals("END:VCARD", true)) {
                current?.let { cards += it.toDraft() }
                current = null
            } else if (current != null && line.contains(':')) {
                val sep = line.indexOf(':')
                val head = line.substring(0, sep)
                val value = unescape(line.substring(sep + 1))
                val parts = head.split(';')
                val name = parts.first().substringBefore('.').uppercase()
                val params = parts.drop(1).joinToString(";").uppercase()
                current?.consume(name, params, value)
            }
        }
        return cards
    }

    private fun unfold(raw: String): String =
        raw.replace("\r\n", "\n").replace("\r", "\n").replace(Regex("\n[ \t]"), "")

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun unescape(value: String): String =
        value.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun phoneType(type: Int): String = when (type) {
        1 -> "HOME"
        2 -> "CELL"
        3 -> "WORK"
        12 -> "MAIN"
        else -> "VOICE"
    }

    private fun emailType(type: Int): String = when (type) {
        2 -> "WORK"
        else -> "INTERNET"
    }

    private class MutableCard {
        var family = ""
        var given = ""
        var middle = ""
        var prefix = ""
        var suffix = ""
        var fn = ""
        var nickname = ""
        var org = ""
        var title = ""
        var notes = ""
        var birthday = ""
        val phones = mutableListOf<PhoneField>()
        val emails = mutableListOf<EmailField>()
        val addresses = mutableListOf<PostalValue>()
        val websites = mutableListOf<String>()

        fun consume(name: String, params: String, value: String) {
            when (name) {
                "FN" -> fn = value
                "N" -> {
                    val bits = value.split(';')
                    family = bits.getOrElse(0) { "" }
                    given = bits.getOrElse(1) { "" }
                    middle = bits.getOrElse(2) { "" }
                    prefix = bits.getOrElse(3) { "" }
                    suffix = bits.getOrElse(4) { "" }
                }
                "NICKNAME" -> nickname = value
                "ORG" -> org = value.substringBefore(';')
                "TITLE" -> title = value
                "NOTE" -> notes = value
                "BDAY" -> birthday = value.take(10)
                "URL" -> if (value.isNotBlank()) websites += value
                "TEL" -> if (value.isNotBlank()) phones += PhoneField(value, telType(params), primary = phones.isEmpty())
                "EMAIL" -> if (value.isNotBlank()) emails += EmailField(value, if ("WORK" in params) 2 else 1)
                "ADR" -> {
                    val bits = value.split(';')
                    addresses += PostalValue(
                        formatted = bits.filter { it.isNotBlank() }.joinToString(", "),
                        street = bits.getOrElse(2) { "" },
                        city = bits.getOrElse(3) { "" },
                        region = bits.getOrElse(4) { "" },
                        postcode = bits.getOrElse(5) { "" },
                        country = bits.getOrElse(6) { "" },
                        type = if ("WORK" in params) 2 else 1,
                    )
                }
            }
        }

        fun toDraft(): ContactDraft {
            val fallbackGiven = if (given.isBlank() && family.isBlank()) fn else given
            return ContactDraft(
                givenName = fallbackGiven,
                middleName = middle,
                familyName = family,
                prefix = prefix,
                suffix = suffix,
                nickname = nickname,
                company = org,
                jobTitle = title,
                phones = phones.ifEmpty { listOf(PhoneField(primary = true)) },
                emails = emails,
                addresses = addresses,
                websites = websites,
                notes = notes,
                birthday = birthday,
            )
        }

        private fun telType(params: String): Int = when {
            "CELL" in params || "MOBILE" in params -> 2
            "WORK" in params -> 3
            "HOME" in params -> 1
            "MAIN" in params -> 12
            else -> 2
        }
    }
}
