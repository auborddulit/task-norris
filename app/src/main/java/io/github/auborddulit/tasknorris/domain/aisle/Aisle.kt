package io.github.auborddulit.tasknorris.domain.aisle

/**
 * Les rayons, dans l'ordre de départ (celui d'un supermarché courant). [OTHER]
 * reste toujours en dernier.
 *
 * [french] et [english] sont les noms écrits dans Nextcloud (`CATEGORIES`) : les
 * deux sont reconnus à la lecture, quelle que soit la langue de l'appli. Ils
 * doivent rester égaux aux textes `aisle_…` de `strings.xml` (un test le
 * vérifie). En changer un ferait perdre les étiquettes déjà écrites.
 */
enum class Aisle(val french: String, val english: String) {
    PRODUCE("Fruits et légumes", "Fruit and vegetables"),
    BAKERY("Boulangerie", "Bakery"),
    MEAT_FISH("Viandes et poissons", "Meat and fish"),
    DELI("Charcuterie et traiteur", "Deli"),
    DAIRY("Crèmerie et œufs", "Dairy and eggs"),
    HOUSEHOLD("Entretien et maison", "Household"),
    HYGIENE("Hygiène et bébé", "Health and baby"),
    PETS("Animaux", "Pets"),
    SAVOURY("Épicerie salée", "Savoury groceries"),
    SWEET("Épicerie sucrée", "Sweet groceries"),
    DRINKS("Boissons", "Drinks"),
    FROZEN("Surgelés", "Frozen"),
    OTHER("Autres", "Other"),
    ;

    companion object {
        /** L'ordre de départ. */
        val DEFAULT_ORDER: List<Aisle> = entries

        private val byName: Map<String, Aisle> =
            entries.flatMap { listOf(fold(it.french) to it, fold(it.english) to it) }.toMap()

        /** Le rayon que nomme une étiquette, ou `null` pour une étiquette d'autre chose. */
        fun fromTag(tag: String?): Aisle? = tag?.let { byName[fold(it)] }

        /**
         * L'ordre complet des rayons à partir de celui qui est enregistré : les
         * rayons qui n'y sont pas suivent dans l'ordre de départ, et [OTHER] ferme
         * la marche.
         */
        fun completeOrder(saved: List<Aisle>): List<Aisle> =
            (saved + DEFAULT_ORDER).distinct().filter { it != OTHER } + OTHER

        /**
         * L'ordre après un glisser-déposer. [shown] : les rayons affichés, dans
         * leur nouvel ordre. Un rayon caché parce qu'il est vide garde sa place.
         */
        fun reorder(order: List<Aisle>, shown: List<Aisle>): List<Aisle> {
            val full = completeOrder(order)
            val moved = shown.filter { it != OTHER }.distinct()
            val next = moved.iterator()
            val movedSet = moved.toSet()
            return completeOrder(full.map { if (it in movedSet) next.next() else it })
        }
    }
}
