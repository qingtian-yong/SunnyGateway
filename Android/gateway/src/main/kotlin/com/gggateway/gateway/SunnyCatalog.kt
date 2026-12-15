package com.gggateway.gateway

/** A single directory for the gateway and the Android UI. Preserve PG's level suffix on the upstream ID. */
object SunnyCatalog {
    private val shortNames = mapOf("gemini-4-neon" to "4n", "gemini-4-hydrogen" to "4h", "gemini-4-carbon" to "4c")

    fun routes(catalog: Catalog): Map<String,String> = buildMap {
        for ((model, ids) in catalog.entries) {
            if (ids.isEmpty() || Catalog.isExcludedAlias(model.name)) continue
            val aliases = listOfNotNull(model.name, model.id, shortNames[model.name])
            for (suffix in listOf("") + model.supportedThinkingVariants().map { it.first }) {
                for (alias in aliases) put(alias + suffix, model.name + suffix)
            }
        }
    }
}
