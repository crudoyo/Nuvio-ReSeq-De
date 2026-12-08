package com.nuvio.tv.livetv.sports

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** OpenLigaDB's bl3 season supplies the fixtures, results and team picker from a single request. */
internal class OpenLigaDb(private val file: File, private val fetch: suspend (Int) -> String) {
    class Season(val year: Int, val fetchedAt: Long, val events: List<SportsEvent>) {
        val teams = events.flatMap { it.sides }.map { it.team }.distinctBy { it.id }
    }

    private val current = MutableStateFlow<Season?>(null)
    val season = current.asStateFlow()
    private val lock = Mutex()
    private var lastAttempt = 0L

    suspend fun refresh(now: Long = System.currentTimeMillis()): Season? = lock.withLock {
        val year = seasonYear(now)
        current.value?.let {
            if (it.year != year || now - it.fetchedAt !in 0..MAX_AGE) current.value = null
        }
        if (current.value == null && file.isFile && now - file.lastModified() in 0..MAX_AGE &&
            now - lastAttempt >= RETRY) {
            current.value = runCatching { parseSeason(file.readText(), year, file.lastModified()) }.getOrNull()
        }
        if (current.value?.let { now - it.fetchedAt in 0 until REFRESH } == true || now - lastAttempt in 0 until RETRY) {
            return@withLock current.value
        }
        try {
            val raw = fetch(year)
            val fresh = parseSeason(raw, year, now) ?: throw IOException("Empty OpenLigaDB season")
            current.value = fresh
            // A cancelled or failed write must leave the previous on-disk season readable.
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(raw)
            if (!temp.renameTo(file)) throw IOException("Could not save OpenLigaDB season")
            file.setLastModified(now)
        } catch (_: IOException) {
            // The previous snapshot keeps its observation time when the provider is offline.
        } catch (_: org.json.JSONException) {
            // A malformed response must not replace the last valid season.
        }
        lastAttempt = now
        current.value
    }

    companion object {
        const val LEAGUE_ID = "openligadb/bl3"
        val league = League(LEAGUE_ID, Sport.FOOTBALL, "3. Liga", "3. LIGA",
            guideWords = listOf("3. Liga", "Dritte Liga", "German 3. Liga"), regions = setOf("OTHER"),
            minutes = 115, color = 0xFFD20515)
        private const val REFRESH = 30 * 60_000L
        private const val RETRY = 5 * 60_000L
        private const val MAX_AGE = 7 * 86_400_000L

        // SoccerDE's verified 3. Liga crests, keyed by OpenLigaDB's club IDs.
        private val crestUrls = mapOf(
            "23" to "alemannia-aachen",
            "102" to "hansa-rostock",
            "107" to "msv-duisburg",
            "109" to "rot-weiss-essen",
            "114" to "sc-verl",
            "126" to "tsv-havelse",
            "171" to "fc-ingolstadt",
            "174" to "sv-wehen-wiesbaden",
            "181" to "jahn-regensburg",
            "185" to "fortuna-dusseldorf",
            "188" to "preussen-munster",
            "398" to "wurzburger-kickers",
            "417" to "1-fc-saarbrucken",
            "529" to "sg-sonnenhof-grossaspach",
            "553" to "waldhof-mannheim",
            "599" to "sv-meppen",
            "1718" to "fortuna-koln",
            "2199" to "viktoria-koln",
        ).mapValues { (_, slug) -> "https://www.footylogos.com/dls/logo/rgba-v1/$slug.png" } + mapOf(
            // The reserve teams use their parent clubs' ESPN crests.
            "184" to "https://a.espncdn.com/i/teamlogos/soccer/500/134.png",
            "2396" to "https://a.espncdn.com/i/teamlogos/soccer/500/7911.png",
        )

        fun teamCrest(teamId: String, providerLogo: String?): String? =
            crestUrls[teamId] ?: providerLogo?.takeIf { it.startsWith("https://") }

        fun seasonYear(at: Long): Int {
            val date = Instant.ofEpochMilli(at).atZone(ZoneId.of("Europe/Berlin"))
            return if (date.monthValue >= 7) date.year else date.year - 1
        }

        private fun JSONObject.text(key: String) = optString(key, "").takeUnless { it.isBlank() || it == "null" }
        private fun JSONObject.team(): TeamInfo? {
            val id = optInt("teamId").takeIf { it > 0 }?.toString() ?: return null
            val name = text("teamName") ?: return null
            val short = text("shortName") ?: name
            return TeamInfo(LEAGUE_ID, id, short, name,
                text("tla") ?: short.take(3).uppercase(Locale.ROOT), null, null, null,
                teamCrest(id, text("teamIconUrl")))
        }

        fun parseSeason(raw: String, year: Int, at: Long): Season? {
            val matches = JSONArray(raw)
            val events = buildList {
                for (i in 0 until matches.length()) {
                    val m = matches.optJSONObject(i) ?: continue
                    if (m.text("leagueShortcut") != "bl3" || m.optInt("leagueSeason") != year) continue
                    val id = m.optInt("matchID").takeIf { it > 0 } ?: continue
                    val start = m.text("matchDateTimeUTC")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: continue
                    val home = m.optJSONObject("team1")?.team() ?: continue
                    val away = m.optJSONObject("team2")?.team() ?: continue
                    val finished = m.optBoolean("matchIsFinished")
                    val results = m.optJSONArray("matchResults")
                    val final = if (finished && results != null) (0 until results.length()).asSequence()
                        .mapNotNull(results::optJSONObject).firstOrNull { it.optInt("resultTypeID") == 2 } else null
                    val homeScore = final?.optInt("pointsTeam1", -1)?.takeIf { it >= 0 }
                    val awayScore = final?.optInt("pointsTeam2", -1)?.takeIf { it >= 0 }
                    val margin = if (homeScore != null && awayScore != null) homeScore - awayScore else 0
                    add(SportsEvent(id = "openligadb:bl3:$id", leagueId = LEAGUE_ID, startMs = start, hasTime = true,
                        state = if (finished) GameState.POST else GameState.PRE, title = "${home.fullName} v ${away.fullName}",
                        subtitle = m.optJSONObject("group")?.text("groupName"), status = if (finished) "FT" else null,
                        home = Side(home, homeScore?.toString(), null, margin > 0, true),
                        away = Side(away, awayScore?.toString(), null, margin < 0, false),
                        source = EventSource.FIXTURES, updatedAt = at, endMs = start + league.minutes * 60_000L,
                        venue = m.optJSONObject("location")?.text("locationStadium")))
                }
            }.distinctBy { it.id }
            return if (events.isEmpty()) null else Season(year, at, events)
        }

        fun parseTable(raw: String, at: Long): Standings? {
            val table = JSONArray(raw)
            val fields = mapOf("gamesPlayed" to "matches", "wins" to "won", "ties" to "draw",
                "losses" to "lost", "pointDifferential" to "goalDiff", "points" to "points")
            val rows = (0 until table.length()).mapNotNull { i ->
                val row = table.optJSONObject(i) ?: return@mapNotNull null
                val team = row.team() ?: return@mapNotNull null
                val values = fields.mapNotNull { (key, field) -> row.text(field)?.let { key to it } }.toMap()
                StandingsRow(team.id, team.fullName, team.name, team.abbr, team.logo, i + 1, values,
                    sortValue = row.optDouble("points", 0.0) * 1000 + row.optDouble("goalDiff", 0.0))
            }
            if (rows.isEmpty()) return null
            val year = seasonYear(at)
            val columns = listOf(StandingsColumn("gamesPlayed", "P"), StandingsColumn("wins", "W"),
                StandingsColumn("ties", "D"), StandingsColumn("losses", "L"),
                StandingsColumn("pointDifferential", "GD"), StandingsColumn("points", "PTS"))
            return Standings(LEAGUE_ID, "$year/${year + 1}", StandingsKind.TABLE, columns,
                listOf(StandingsGroup(league.name, null, rows)), "OpenLigaDB", at)
        }
    }
}
