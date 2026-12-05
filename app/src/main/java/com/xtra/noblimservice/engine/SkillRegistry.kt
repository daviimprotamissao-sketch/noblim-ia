package com.xtra.noblimservice.engine

class SkillRegistry {
    private val skills = linkedMapOf<String, SkillManifest>()

    @Synchronized
    fun install(manifest: SkillManifest) {
        require(manifest.id.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}")))
        require(manifest.version.isNotBlank())
        check(skills.putIfAbsent(manifest.id, manifest) == null) {
            "Skill already installed: ${manifest.id}"
        }
    }

    @Synchronized
    fun list(): List<SkillManifest> = skills.values.toList()

    @Synchronized
    fun remove(id: String): Boolean = skills.remove(id) != null
}
