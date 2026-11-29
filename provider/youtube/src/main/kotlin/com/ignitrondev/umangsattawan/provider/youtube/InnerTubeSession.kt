/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.provider.youtube

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Owns the InnerTubeX objects for one app process. Internal to this module: callers only see
 * Auralis domain types.
 *
 * Privacy (spec section 12): no remote player-config store is passed to the cipher service or
 * config parser, so InnerTubeX never downloads config from GitHub. All traffic goes to YouTube
 * hosts only.
 */
internal class InnerTubeSession(
    httpClientFactory: () -> HttpClient = ::defaultHttpClient,
    logger: InnerTubeLogger = InnerTubeLogger.NONE,
    attestation: AttestationProvider? = null,
) : AutoCloseable {

    constructor(
        httpClient: HttpClient,
        logger: InnerTubeLogger = InnerTubeLogger.NONE,
        attestation: AttestationProvider? = null,
    ) : this(
        httpClientFactory = { httpClient },
        logger = logger,
        attestation = attestation,
    )

    private val httpClientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { httpClientFactory() }
    val httpClient: HttpClient by httpClientDelegate

    private val innerTubeDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        InnerTube(httpClient = httpClient, logger = logger).apply {
            // InnerTubeX would send the full device tag (for example "en-ID"), which search rejects.
            locale = youTubeLocaleFor(java.util.Locale.getDefault())
        }
    }
    val innerTube: InnerTube by innerTubeDelegate

    private val cipherService by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        YouTubeCipherService(httpClient = httpClient, remotePlayerConfigStore = null, logger = logger)
    }

    val extractor: InnerTubeExtractor by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(
                httpClient = httpClient,
                innerTube = innerTube,
                remotePlayerConfigStore = null,
                logger = logger,
                cipherService = cipherService,
            ),
            cipherService = cipherService,
            innerTube = innerTube,
            tokenProvider = attestation?.let(::AttestationTokenProvider),
            logger = logger,
        )
    }

    override fun close() {
        if (innerTubeDelegate.isInitialized()) innerTube.close()
        if (httpClientDelegate.isInitialized()) httpClient.close()
    }

    companion object {
        /** InnerTube JSON changes often; unknown keys are expected and ignored. */
        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        /** Upper bound for one InnerTube JSON response, so a broken reply cannot exhaust memory. */
        const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

        /**
         * HTTP client set up the way InnerTubeX expects: JSON request bodies through
         * ContentNegotiation, and redirects left to the library, which follows them itself.
         */
        fun defaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 15_000
            }
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            followRedirects = false
        }
    }
}
