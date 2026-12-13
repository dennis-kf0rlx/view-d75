package org.dsh.d75settings.domain

/** Display formatting for values + catalog help hints (mirrors the approved prototype). */
object Formatting {

    /** Human-readable current value for a row / detail line. */
    fun formatValue(setting: CatalogSetting, value: Value): String = when {
        value is Value.Flag -> if (value.v) "On" else "Off"
        value is Value.Num && setting.type == "select" ->
            optionLabel(setting, value.v) ?: value.v.toString()
        value is Value.Num -> value.v.toString()
        value is Value.Text -> value.v.ifEmpty { "—" }
        else -> "—"
    }

    /** Help / hint line for the detail sheet (description first, then type-derived hint). */
    fun metaHint(setting: CatalogSetting): String {
        if (setting.description.isNotBlank()) return setting.description
        val m = setting.meta
        return when (setting.type) {
            "select" -> {
                val opts = setting.optionList()
                when {
                    opts.isEmpty() -> ""
                    opts.size <= 6 -> "Options: " + opts.joinToString(", ") { it.label }
                    else -> "${opts.size} options (see dropdown)."
                }
            }
            "toggle" -> "Toggle. Stages on tap — nothing is written until Apply & verify."
            "number" -> {
                val lo = setting.min ?: m.min ?: 0
                val hi = setting.max ?: m.max ?: 255
                val step = setting.step ?: m.step ?: 1
                val sb = StringBuilder("Allowed $lo–$hi")
                if (step > 1) sb.append(" (step $step)")
                if (!setting.allowed_values.isNullOrEmpty()) sb.append(" · restricted value set")
                sb.append(".")
                sb.toString()
            }
            "text" -> {
                val len = m.length ?: setting.maxlength ?: 16
                val sb = StringBuilder("Max $len characters")
                val enc = m.encoding
                if (!enc.isNullOrBlank() && !enc.equals("utf8", true) && !enc.equals("utf-8", true)) {
                    sb.append(" ($enc encoding — encode-check before send)")
                }
                sb.append(".")
                sb.toString()
            }
            else -> ""
        }
    }

    /** Breadcrumb for search results / detail: "Section › subgroup · menu NNN". */
    fun breadcrumb(sectionTitle: String, subgroup: String?, menu: String): String {
        val secSub = if (!subgroup.isNullOrBlank()) "$sectionTitle › $subgroup" else sectionTitle
        val menuPart = if (menu.isNotBlank()) "menu $menu" else "no menu #"
        return "$secSub · $menuPart"
    }
}
