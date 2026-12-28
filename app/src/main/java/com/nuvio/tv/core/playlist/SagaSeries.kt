package com.nuvio.tv.core.playlist

/**
 * The series of the sagas, shown only when asked. Each one names the film it comes after, by its place in the
 * release order: [after] when watching by release, [told] when following the story. 0 is before the first film.
 */
object SagaSeries {
    private class Show(val title: SagaFilm, val after: Int, val told: Int, val rank: Int)

    /** [rank] settles the story between series that follow the same film. */
    private fun show(id: String, name: String, year: String, after: Int, told: Int = after, rank: Int = 0) =
        Show(SagaFilm(id, name, year, "series"), after, told, rank)

    private val shows: Map<String, List<Show>> by lazy {
        mapOf(
            "Marvel (MCU)" to listOf(
                show("tt2364582", "Les Agents du SHIELD", "2013", 7),
                show("tt3475734", "Agent Carter", "2015", 10, 5),
                show("tt3322312", "Daredevil", "2015", 10, 15),
                show("tt2357547", "Jessica Jones", "2015", 12, 15),
                show("tt3322314", "Luke Cage", "2016", 13, 12),
                show("tt3322310", "Iron Fist", "2017", 14, 12),
                show("tt4230076", "The Defenders", "2017", 16, 12),
                show("tt5675620", "The Punisher", "2017", 17, 16),
                show("tt9140560", "WandaVision", "2021", 23, 22, 2),
                show("tt9208876", "Falcon et le Soldat de l'Hiver", "2021", 23, 22, 3),
                show("tt9140554", "Loki", "2021", 23, 22, 0),
                show("tt10168312", "What If...?", "2021", 24, 22, 1),
                show("tt10160804", "Hawkeye", "2021", 26, 28),
                show("tt10234724", "Moon Knight", "2022", 27, 28),
                show("tt10857164", "Ms. Marvel", "2022", 28, 30),
                show("tt10857160", "She-Hulk : Avocate", "2022", 29, 30),
                show("tt13157618", "Secret Invasion", "2023", 32),
                show("tt13966962", "Echo", "2024", 33, 30),
                show("tt15571732", "Agatha All Along", "2024", 34),
                show("tt18923754", "Daredevil: Born Again", "2025", 35, 34),
                show("tt13623126", "Ironheart", "2025", 36, 29),
                show("tt13968252", "Eyes of Wakanda", "2025", 37, 0),
                show("tt21066182", "Wonder Man", "2026", 37),
            ),
            "Star Wars" to listOf(
                show("tt0458290", "Star Wars: The Clone Wars", "2008", 6, 5),
                show("tt2930604", "Star Wars Rebels", "2014", 6, 10, 5),
                show("tt8336340", "Star Wars Resistance", "2018", 10, 7),
                show("tt8111088", "The Mandalorian", "2019", 10, 3),
                show("tt12708542", "Star Wars: The Bad Batch", "2021", 11, 6, 0),
                show("tt13668894", "Le Livre de Boba Fett", "2021", 11, 3),
                show("tt8466564", "Obi-Wan Kenobi", "2022", 11, 10, 4),
                show("tt9253284", "Andor", "2022", 11, 10, 6),
                show("tt20723374", "Star Wars: Tales of the Jedi", "2022", 11, 6, 1),
                show("tt13622776", "Ahsoka", "2023", 11, 3),
                show("tt32019314", "Star Wars: Tales of the Empire", "2024", 11, 6, 2),
                show("tt12262202", "The Acolyte", "2024", 11, 0),
                show("tt20600980", "Star Wars: Skeleton Crew", "2024", 11, 3),
                show("tt36414431", "Star Wars: Tales of the Underworld", "2025", 11, 6, 3),
            ),
            "Le Seigneur des Anneaux" to listOf(
                show("tt7631058", "Les Anneaux de pouvoir", "2022", 6, 0),
            ),
            "Indiana Jones" to listOf(
                show("tt0103586", "Les Aventures du jeune Indiana Jones", "1992", 3, 0),
            ),
            "Retour vers le futur" to listOf(
                show("tt0101042", "Retour vers le futur (dessin animé)", "1991", 3),
            ),
            "Jurassic Park" to listOf(
                show("tt10436228", "Jurassic World : La Colo du Crétacé", "2020", 5, 4),
                show("tt29899148", "Jurassic World : La Théorie du chaos", "2024", 6, 5),
            ),
            "Fast and Furious" to listOf(
                show("tt8322592", "Fast & Furious : Les Espions dans la course", "2019", 8),
            ),
            "John Wick" to listOf(
                show("tt6486762", "Le Continental : Dans l'univers de John Wick", "2023", 4),
            ),
            "Alien" to listOf(
                show("tt13623632", "Alien: Earth", "2025", 7, 6),
            ),
            "Terminator" to listOf(
                show("tt0851851", "Terminator : Les Chroniques de Sarah Connor", "2008", 3),
                show("tt14153236", "Terminator Zero", "2024", 6),
            ),
            "Dune" to listOf(
                show("tt10466872", "Dune: Prophecy", "2024", 2),
            ),
            "X-Men" to listOf(
                show("tt5114356", "Legion", "2017", 9, 13),
                show("tt4396630", "The Gifted", "2017", 10, 13),
            ),
            "DC (DCEU)" to listOf(
                show("tt13146488", "Peacemaker", "2022", 10),
            ),
            "Kung Fu Panda" to listOf(
                show("tt1545214", "Kung Fu Panda : L'Incroyable Légende", "2011", 2),
                show("tt18783984", "Kung Fu Panda : Le Chevalier Dragon", "2022", 3),
            ),
            "Dragons" to listOf(
                show("tt2325846", "Dragons : Cavaliers de Beurk", "2012", 1),
                show("tt4816058", "Dragons : Par-delà les rives", "2015", 2, 1),
            ),
            "Madagascar" to listOf(
                show("tt0892700", "Les Pingouins de Madagascar", "2008", 2),
            ),
            "Cars" to listOf(
                show("tt11981568", "Cars : Sur la route", "2022", 3),
            ),
            "Monstres & Cie" to listOf(
                show("tt8610082", "Monstres et Cie : Au travail", "2021", 2, 1),
            ),
            "Vice-versa" to listOf(
                show("tt33088401", "Dream Productions", "2024", 2, 1),
            ),
            "Zootopie" to listOf(
                show("tt13622956", "Zootopie+", "2022", 1),
            ),
            "Sonic" to listOf(
                show("tt18291136", "Knuckles", "2024", 2),
            ),
            "Jason Bourne" to listOf(
                show("tt8289480", "Treadstone", "2019", 5),
            ),
            "Men in Black" to listOf(
                show("tt0127385", "Men in Black (dessin animé)", "1997", 1),
            ),
            "American Nightmare (The Purge)" to listOf(
                show("tt6110648", "American Nightmare (la série)", "2018", 4, 3),
            ),
            "Ça" to listOf(
                show("tt19244304", "Ça : Bienvenue à Derry", "2025", 2, 0),
            ),
            "Percy Jackson" to listOf(
                show("tt12324366", "Percy Jackson et les Olympiens", "2023", 2),
            ),
            "SOS Fantômes" to listOf(
                show("tt0090506", "SOS Fantômes (dessin animé)", "1986", 1),
            ),
            "MonsterVerse" to listOf(
                show("tt13929756", "Skull Island", "2023", 4, 2),
                show("tt17220216", "Monarch: Legacy of Monsters", "2023", 4, 1),
            ),
            "Tron" to listOf(
                show("tt1812523", "Tron : La Révolte", "2012", 2, 1),
            ),
            "Blade Runner" to listOf(
                show("tt9359796", "Blade Runner: Black Lotus", "2021", 2, 1),
            ),
            "Le Chat potté" to listOf(
                show("tt3807034", "Les Aventures du Chat potté", "2015", 1),
            ),
            "Astérix (films)" to listOf(
                show("tt14164922", "Astérix et Obélix : Le Combat des chefs", "2025", 5),
            ),
        )
    }

    fun count(saga: Saga): Int = shows[saga.name]?.size ?: 0

    fun of(id: String?): String? = shows.entries.firstOrNull { (_, all) -> all.any { it.title.id == id } }?.key

    /** The orders of [saga] with its series in their place among the films. */
    fun orders(saga: Saga): List<SagaOrder> {
        val all = shows[saga.name] ?: return saga.orders
        val released = saga.orders.first().films
        return saga.orders.mapIndexed { index, order ->
            val story = index > 0
            val placed = if (story) all.sortedBy { it.rank } else all
            fun following(place: Int) = placed.filter { (if (story) it.told else it.after) == place }.map { it.title }
            SagaOrder(order.label, following(0) + order.films.flatMap { film -> listOf(film) + following(released.indexOf(film) + 1) })
        }
    }
}

/** "39 films · 23 séries" */
fun SagaOrder.contents(): String {
    val series = films.count { it.isSeries }
    val movies = films.size - series
    return listOfNotNull(
        "$movies films",
        series.takeIf { it > 0 }?.let { if (it == 1) "1 série" else "$it séries" },
    ).joinToString("  ·  ")
}

/** The name of the playlist made from [order]. */
fun Saga.playlistName(order: SagaOrder): String =
    (if (orders.size > 1) "$name : ${order.label}" else name) + if (order.films.any { it.isSeries }) " + séries" else ""
