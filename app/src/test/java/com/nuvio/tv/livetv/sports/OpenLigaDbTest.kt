package com.nuvio.tv.livetv.sports

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant

class OpenLigaDbTest {
    @get:Rule val folder = TemporaryFolder()
    private val now = Instant.parse("2026-12-01T20:00:00Z").toEpochMilli()
    private val match = """{"matchID":7,"leagueShortcut":"bl3","leagueSeason":2026,"matchDateTimeUTC":"2026-11-28T13:00:00Z",
        "team1":{"teamId":1,"teamName":"Home FC","shortName":"Home"},"team2":{"teamId":2,"teamName":"Away FC"},
        "group":{"groupName":"16. Spieltag"},"matchIsFinished":true,"matchResults":[
        {"resultTypeID":2,"pointsTeam1":2,"pointsTeam2":0},{"resultTypeID":1,"pointsTeam1":0,"pointsTeam2":0}]}"""

    @Test fun pickerAndGuideUseOneFootballLeague() {
        val settings = SportsSettings(region = "OTHER")
        val league = SportsCatalog.browseOrdered(settings).single { it.sport == Sport.FOOTBALL && it.name == "3. Liga" }
        assertEquals(OpenLigaDb.LEAGUE_ID, league.id)
        assertTrue(SportsCatalog.shown(league, settings))
        assertTrue(SportsCompetitions.hasTeams(league.id))
        val node = SportsTaxonomy.classifyProgramme("Dritte Liga", null)!!
        assertEquals(league.id, SportsCompetitions.canonicalId("taxonomy/" + node.id))
        assertFalse(SportsTaxonomy.accepts(league, setOf(node.id)))
        assertNotEquals(SportsCatalog.teamFamily("soccer/ger.1"), SportsCatalog.teamFamily(league.id))
    }

    @Test fun seasonKeepsUtcKickoffHomeAwayAndConfirmedFinal() {
        val season = OpenLigaDb.parseSeason("[$match,$match]", 2026, now)!!
        val event = season.events.single()
        assertEquals("openligadb:bl3:7", event.id)
        assertEquals(Instant.parse("2026-11-28T13:00:00Z").toEpochMilli(), event.startMs)
        assertEquals(setOf("Home FC", "Away FC"), season.teams.map { it.fullName }.toSet())
        assertEquals(GameState.POST, event.state)
        assertEquals("2", event.home?.score)
        assertEquals("0", event.away?.score)
        assertTrue(event.home!!.winner)
        val unfinished = OpenLigaDb.parseSeason("[${match.replace("true", "false")}]", 2026, now)!!.events.single()
        assertEquals(GameState.PRE, unfinished.state)
        assertNull(unfinished.home?.score)
        val halfOnly = OpenLigaDb.parseSeason("[${match.replace("\"resultTypeID\":2", "\"resultTypeID\":1")}]", 2026, now)!!
        assertNull(halfOnly.events.single().away?.score)
        assertNull(OpenLigaDb.parseSeason("[$match]", 2025, now))
        assertNull(OpenLigaDb.parseSeason("[${match.replace("bl3", "bl2")}]", 2026, now))
    }

    @Test fun tableUsesFixtureTeamIdsAndProviderOrder() {
        val raw = """[{"teamId":2,"teamName":"Away FC","points":21,"goalDiff":5,"matches":10},
            {"teamId":1,"teamName":"Home FC","points":18,"goalDiff":-1,"matches":10}]"""
        val table = OpenLigaDb.parseTable(raw, now)!!
        assertEquals("2026/2027", table.season)
        assertEquals("OpenLigaDB", table.source)
        val rows = table.groups.single().rows
        assertEquals(listOf("2", "1"), rows.map { it.id })
        assertEquals(listOf(1, 2), rows.map { it.pos })
        assertEquals("-1", rows.last().values["pointDifferential"])
        assertEquals("21", rows.first().values["points"])
    }

    @Test fun standingsAndFixturesUseTheSamePngCrests() {
        val oldLogo = "https://upload.wikimedia.org/wikipedia/en/c/c8/Msv_duisburg%28new%29.svg"
        val duisburg = """{"teamId":107,"teamName":"MSV Duisburg","teamIconUrl":"$oldLogo"}"""
        val stuttgart = """{"teamId":184,"teamName":"VfB Stuttgart II"}"""
        val fixture = match.replace("""{"teamId":1,"teamName":"Home FC","shortName":"Home"}""", duisburg)
            .replace("""{"teamId":2,"teamName":"Away FC"}""", stuttgart)
        val teams = OpenLigaDb.parseSeason("[$fixture]", 2026, now)!!.teams.associate { it.id to it.logo }
        val rows = OpenLigaDb.parseTable("[$duisburg,$stuttgart]", now)!!.groups.single().rows

        assertEquals("https://www.footylogos.com/dls/logo/rgba-v1/msv-duisburg.png", teams["107"])
        assertEquals("https://a.espncdn.com/i/teamlogos/soccer/500/134.png", teams["184"])
        assertEquals(teams, rows.associate { it.id to it.logo })
        assertEquals(teams["107"], OpenLigaDb.teamCrest("107", oldLogo))
        assertEquals("https://example.com/new-team.png", OpenLigaDb.teamCrest("9999", "https://example.com/new-team.png"))
        assertNull(OpenLigaDb.teamCrest("9999", "http://example.com/new-team.png"))
    }

    @Test fun seasonBoundaryUsesBerlinTime() {
        assertEquals(2025, OpenLigaDb.seasonYear(Instant.parse("2026-06-30T21:59:59Z").toEpochMilli()))
        assertEquals(2026, OpenLigaDb.seasonYear(Instant.parse("2026-06-30T22:00:00Z").toEpochMilli()))
    }

    @Test fun cacheReusesSeasonAndKeepsOriginalTimeDuringOutage() = runBlocking {
        var requests = 0
        val file = File(folder.root, "season.json")
        val db = OpenLigaDb(file) { requests++; "[$match]" }
        assertEquals(now, db.refresh(now)?.fetchedAt)
        assertEquals(now, db.refresh(now + 60_000)?.fetchedAt)
        assertEquals(1, requests)
        val offline = OpenLigaDb(file) { throw IOException("offline") }
        assertEquals(now, offline.refresh(now + 3_600_000)?.fetchedAt)
        assertNull(offline.refresh(now + 8 * 86_400_000L))
    }
}
