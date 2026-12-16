package io.github.auborddulit.tasknorris.domain

/** Numéro de version X.Y.Z, lu depuis le `versionName` d'une appli. */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {

    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val PATTERN = Regex("""^\s*v?(\d+)(?:\.(\d+))?(?:\.(\d+))?""")

        /**
         * Lit le début d'un nom de version (« 1.5.2 », « v1.2 », « 1.5.2-beta1 »).
         * Renvoie null si le texte ne commence pas par un nombre.
         */
        fun parse(text: String?): Version? {
            val match = PATTERN.find(text ?: return null) ?: return null
            val (major, minor, patch) = match.destructured
            return Version(
                major = major.toIntOrNull() ?: return null,
                minor = minor.toIntOrNull() ?: 0,
                patch = patch.toIntOrNull() ?: 0,
            )
        }
    }
}
