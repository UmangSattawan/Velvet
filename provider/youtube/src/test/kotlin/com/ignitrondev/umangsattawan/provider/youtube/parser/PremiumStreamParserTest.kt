/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.provider.youtube.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PremiumStreamParserTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun accountMenu_detectsFreeAccountUpsell() {
        val payload = json.parseToJsonElement(
            """
            {
              "actions": [
                {
                  "openPopupAction": {
                    "popup": {
                      "multiPageMenuRenderer": {
                        "header": {
                          "activeAccountHeaderRenderer": {
                            "accountName": { "runs": [ { "text": "Umang" } ] }
                          }
                        },
                        "sections": [
                          {
                            "multiPageMenuSectionRenderer": {
                              "items": [
                                {
                                  "compactLinkRenderer": {
                                    "title": { "runs": [ { "text": "Get Music Premium" } ] },
                                    "icon": { "iconType": "YOUTUBE_MUSIC" }
                                  }
                                }
                              ]
                            }
                          }
                        ]
                      }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject

        assertEquals(false, PremiumStreamParser.parsePremiumStatus(payload))
    }

    @Test
    fun accountMenu_detectsActivePremiumBenefits() {
        val payload = json.parseToJsonElement(
            """
            {
              "actions": [
                {
                  "openPopupAction": {
                    "popup": {
                      "multiPageMenuRenderer": {
                        "header": {
                          "activeAccountHeaderRenderer": {
                            "accountName": { "runs": [ { "text": "Umang" } ] }
                          }
                        },
                        "sections": [
                          {
                            "multiPageMenuSectionRenderer": {
                              "items": [
                                {
                                  "compactLinkRenderer": {
                                    "title": { "runs": [ { "text": "Your Premium benefits" } ] },
                                    "icon": { "iconType": "YOUTUBE_PREMIUM" }
                                  }
                                },
                                {
                                  "compactLinkRenderer": {
                                    "title": { "runs": [ { "text": "Paid memberships" } ] },
                                    "navigationEndpoint": { "browseEndpoint": { "browseId": "SPunlimited" } }
                                  }
                                }
                              ]
                            }
                          }
                        ]
                      }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        ).jsonObject

        assertEquals(true, PremiumStreamParser.parsePremiumStatus(payload))
    }

    @Test
    fun membershipsBrowse_confirmsActiveSubscription() {
        val activePayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "title": "YouTube Premium",
                                "subtitle": "Individual membership • Next billing Dec 1",
                                "action": "Manage membership"
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val freePayload = json.parseToJsonElement(
            """
            {
              "contents": {
                "promo": "Try it free — Get YouTube Premium"
              }
            }
            """.trimIndent(),
        ).jsonObject

        assertTrue(PremiumStreamParser.parseMembershipsBrowse(activePayload))
        assertFalse(PremiumStreamParser.parseMembershipsBrowse(freePayload))
    }

    @Test
    fun highBitrateAudio_prefers256kbpsOpusThenAacAndIgnoresStandard128kbps() {
        val premiumPlayer = json.parseToJsonElement(
            """
            {
              "playabilityStatus": { "status": "OK" },
              "playerConfig": { "audioConfig": { "loudnessDb": -1.4 } },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "itag": 251,
                    "url": "https://rr1.googlevideo.com/audio160",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 148000
                  },
                  {
                    "itag": 141,
                    "url": "https://rr1.googlevideo.com/audio256aac",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 256000,
                    "contentLength": "6200000"
                  },
                  {
                    "itag": 774,
                    "url": "https://rr1.googlevideo.com/audio256opus",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 258000,
                    "contentLength": "6400000"
                  }
                ]
              }
            }
            """.trimIndent(),
        ).jsonObject

        val best = PremiumStreamParser.parseHighBitrateAudio(premiumPlayer)
        assertNotNull(best)
        assertEquals("https://rr1.googlevideo.com/audio256opus", best!!.url)
        assertEquals(258_000, best.bitrateBps)
        assertEquals(-1.4, best.loudnessDb!!, 0.01)

        val standardPlayer = json.parseToJsonElement(
            """
            {
              "playabilityStatus": { "status": "OK" },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "itag": 251,
                    "url": "https://rr1.googlevideo.com/audio160",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 148000
                  }
                ]
              }
            }
            """.trimIndent(),
        ).jsonObject

        assertNull(PremiumStreamParser.parseHighBitrateAudio(standardPlayer))
    }
}
