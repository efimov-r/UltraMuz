/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

/**
 * The updater's one source: this app's own releases on GitHub. Each test stands in for it
 * with a fake network, says what it answers, and sees every address that was asked.
 */
// Robolectric, for Android's own org.json — the plain JVM has only stubs of it.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdaterSourcesTest {
    private val realApi = Updater.api
    private val github = "https://github.test/repos/ultramuz"
    private val json = headersOf("Content-Type", "application/json")
    private val asked = mutableListOf<String>()

    private fun release(tag: String, apk: String, url: String) = """
        {"tag_name":"$tag","body":"notes for $tag","published_at":"2026-10-06T00:00:00Z",
         "prerelease":false,
         "assets":[{"name":"$apk","browser_download_url":"$url","size":27000000}]}
    """.trimIndent()

    /** A fake network: each address answers what [routes] says, anything else is a 404. */
    private fun network(routes: Map<String, Pair<HttpStatusCode, String>>) {
        Updater.client = HttpClient(MockEngine { request ->
            asked += request.url.toString()
            val (status, body) = routes[request.url.toString()] ?: (HttpStatusCode.NotFound to "{}")
            respond(body, status, json)
        })
    }

    @Before
    fun setUp() {
        Updater.api = github
    }

    @After
    fun tearDown() {
        Updater.client = HttpClient()
        Updater.api = realApi
    }

    @Test
    fun `updates come from this app's own repository`() {
        assertEquals("https://api.github.com/repos/efimov-r/UltraMuz", realApi)
    }

    @Test
    fun `the newest release on GitHub is used`() = runBlocking {
        network(mapOf(
            "$github/releases/latest" to (HttpStatusCode.OK to release("v9.17.0", "UltraMuz.apk", "https://github.test/9.17.0/UltraMuz.apk")),
        ))
        val r = Updater.latestFromGitHub(includeBetas = false)
        assertEquals("9.17.0", r?.versionName)
        assertEquals("https://github.test/9.17.0/UltraMuz.apk", r?.assets?.single()?.downloadUrl)
    }

    @Test
    fun `no releases yet is no update, not a failure`() = runBlocking {
        network(mapOf(
            "$github/releases/latest" to (HttpStatusCode.NotFound to """{"message":"Not Found","status":"404"}"""),
        ))
        val (release, hasUpdate) = Updater.checkForUpdate(forceRefresh = true).getOrThrow()
        assertNull(release)
        assertFalse(hasUpdate)
    }

    @Test
    fun `no releases yet is no update with betas on too`() = runBlocking {
        network(mapOf(
            "$github/releases?per_page=20" to (HttpStatusCode.OK to "[]"),
        ))
        assertNull(Updater.latestFromGitHub(includeBetas = true))
    }

    @Test
    fun `GitHub refusing fails the check, and nobody else is asked`() = runBlocking {
        network(mapOf(
            "$github/releases/latest" to (HttpStatusCode.Forbidden to """{"message":"rate limit exceeded"}"""),
        ))
        assertTrue(Updater.checkForUpdate(forceRefresh = true).isFailure)
        assertEquals(listOf("$github/releases/latest"), asked)
    }
}
