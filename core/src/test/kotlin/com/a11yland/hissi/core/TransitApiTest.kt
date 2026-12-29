package com.a11yland.hissi.core

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

// No Swift counterpart: URLSession kept this orchestration untestable on iOS.
// The mock engine makes the pagination contract cheap to pin down here —
// deliberately more coverage than the port point, not less.
class TransitApiTest {
    private fun elevatorsPage(ids: List<Int>, totalPages: Int) = """
        { "docs": [ ${ids.joinToString(",") { """{ "id": $it, "elevator_type": "elevator" }""" }} ],
          "hasNextPage": false, "totalPages": $totalPages }
    """

    private fun api(engine: MockEngine, pageCounts: PageCountStore = InMemoryPageCountStore()) =
        TransitApi(engine = engine, token = "trtok_test", pageCounts = pageCounts)

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun fetchesAllPagesAndRemembersTheCount() = runTest {
        val engine = MockEngine { request ->
            when (request.url.parameters["page"]) {
                "1" -> respond(elevatorsPage(listOf(1), totalPages = 3), headers = jsonHeaders)
                "2" -> respond(elevatorsPage(listOf(2), totalPages = 3), headers = jsonHeaders)
                "3" -> respond(elevatorsPage(listOf(3), totalPages = 3), headers = jsonHeaders)
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        val pageCounts = InMemoryPageCountStore()
        val items = api(engine, pageCounts).fetchAllPages(
            TransitApi.ELEVATORS,
            parse = AccessibilityCloudClient::parseElevators,
        )
        assertContentEquals(listOf("1", "2", "3"), items.orEmpty().map { it.id })
        // The next build speculates with the remembered count.
        assertEquals(3, pageCounts.hint(TransitApi.ELEVATORS))
    }

    @Test
    fun speculativePagesGoOutAlongsidePageOne() = runTest {
        val pageCounts = InMemoryPageCountStore().apply { remember(3, TransitApi.ELEVATORS) }
        val requestedPages = mutableListOf<String>()
        val engine = MockEngine { request ->
            requestedPages.add(request.url.parameters["page"] ?: "?")
            respond(
                elevatorsPage(listOf(requestedPages.size), totalPages = 3),
                headers = jsonHeaders,
            )
        }
        api(engine, pageCounts).fetchAllPages(
            TransitApi.ELEVATORS,
            parse = AccessibilityCloudClient::parseElevators,
        )
        // Pages 2 and 3 were requested speculatively — no second wave needed.
        assertEquals(listOf("1", "2", "3"), requestedPages.sorted())
        assertEquals(3, requestedPages.size)
    }

    // All-or-nothing: a lost page would silently drop elevators.
    @Test
    fun aFailedPageFailsTheWholeList() = runTest {
        val engine = MockEngine { request ->
            when (request.url.parameters["page"]) {
                "1" -> respond(elevatorsPage(listOf(1), totalPages = 2), headers = jsonHeaders)
                else -> respondError(HttpStatusCode.InternalServerError)
            }
        }
        assertNull(
            api(engine).fetchAllPages(
                TransitApi.ELEVATORS,
                parse = AccessibilityCloudClient::parseElevators,
            ),
        )
    }

    @Test
    fun emptyFirstPageIsAFailureUnlessLegitimate() = runTest {
        val engine = MockEngine {
            respond("""{ "docs": [], "totalPages": 1 }""", headers = jsonHeaders)
        }
        assertNull(
            api(engine).fetchAllPages(TransitApi.ELEVATORS, parse = AccessibilityCloudClient::parseElevators),
        )
        // An empty page of active status spans is legitimate (nothing broken).
        val spans = api(engine).fetchAllPages(
            TransitApi.STATUS_SPANS,
            emptyFirstPageIsFailure = false,
            parse = AccessibilityCloudClient::parseStatusSpans,
        )
        assertTrue(spans.orEmpty().isEmpty())
    }

    @Test
    fun targetedFetchJoinsInlineSpans() = runTest {
        var query: String? = null
        val engine = MockEngine { request ->
            query = request.url.parameters["where[id][in]"]
            respond(fixtureData("elevators_targeted"), headers = jsonHeaders)
        }
        val equipment = api(engine).fetchEquipment(listOf("7187", "5373", "888"))
        assertEquals("7187,5373,888", query)
        assertContentEquals(listOf("7187", "5373", "888"), equipment.orEmpty().map { it.id })
        assertEquals(false, equipment.orEmpty().first { it.id == "7187" }.isWorking)
    }

    @Test
    fun httpErrorMeansNullNotEmpty() = runTest {
        val engine = MockEngine { respondError(HttpStatusCode.Unauthorized) }
        assertNull(api(engine).fetchEquipment(listOf("7187")))
    }

    // The history request (FR27): one page of 500, newest first, the window
    // as the end_date filter, out_of_service and unknown only.
    @Test
    fun statusHistoryRequestsTheWindowOfOneElevator() = runTest {
        var query: Map<String, List<String>>? = null
        var path: String? = null
        val engine = MockEngine { request ->
            query = request.url.parameters.names().associateWith { request.url.parameters.getAll(it).orEmpty() }
            path = request.url.encodedPath
            respond(fixtureData("status_spans_history"), headers = jsonHeaders)
        }
        val spans = api(engine).fetchStatusHistory("101", now = fixtureNow)
        val params = checkNotNull(query)
        assertEquals("/api/status-spans", path)
        assertEquals("101", params.getValue("where[elevator][equals]").single())
        assertEquals("out_of_service,unknown", params.getValue("where[operational_status][in]").single())
        assertEquals("2026-04-02T12:00:00Z", params.getValue("where[or][1][end_date][greater_than]").single())
        assertEquals("false", params.getValue("where[or][0][end_date][exists]").single())
        assertEquals("-start_date", params.getValue("sort").single())
        assertEquals("500", params.getValue("limit").single())
        assertEquals("1", params.getValue("page").single())
        assertEquals(3, spans.orEmpty().size)
    }

    @Test
    fun statusHistoryOfANonNumericIdSendsNoRequest() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls += 1
            respond("{}", headers = jsonHeaders)
        }
        assertNull(api(engine).fetchStatusHistory("brokenlifts-900009103-0"))
        assertEquals(0, calls)
    }
}

