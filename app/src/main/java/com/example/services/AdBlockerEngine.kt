package com.example.services

import android.net.Uri
import android.webkit.WebResourceResponse
import com.example.config.StreamProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayInputStream

/**
 * Built-in Ad Blocker & Redirect Guard for embedded WebView video players.
 * Blocks ad networks, pop-unders, external intent spawns, and suspicious redirect domains
 * while keeping main embed hosts and legitimate HLS/MP4/CDN media playback intact.
 */
class AdBlockerEngine {
    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val _lastBlockedHost = MutableStateFlow<String?>(null)
    val lastBlockedHost: StateFlow<String?> = _lastBlockedHost.asStateFlow()

    fun resetSessionStats() {
        _blockedCount.value = 0
        _lastBlockedHost.value = null
    }

    fun recordBlockedEvent(target: String): Int {
        val host = runCatching { Uri.parse(target).host }.getOrNull() ?: target
        _lastBlockedHost.value = host
        var newValue = 0
        _blockedCount.update { current ->
            newValue = current + 1
            newValue
        }
        return newValue
    }

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    fun shouldBlockResource(
        url: String,
        activeProvider: StreamProvider,
        enabled: Boolean
    ): Boolean {
        if (!enabled) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "blob" || scheme == "data" || scheme == "about") return false

        val host = uri.host?.lowercase().orEmpty()
        if (host.isEmpty()) return false

        // Always allow active provider host(s) and legitimate video/subtitle streams
        if (isProviderHost(host, activeProvider)) return false
        val path = uri.path?.lowercase().orEmpty()
        if (MEDIA_EXTENSIONS.any { path.endsWith(it) }) return false

        if (BLOCKED_DOMAINS.any { blocked -> host == blocked || host.endsWith(".$blocked") }) {
            recordBlockedEvent(host)
            return true
        }

        val fullLower = url.lowercase()
        if (AD_URL_KEYWORDS.any { keyword -> fullLower.contains(keyword) }) {
            recordBlockedEvent(host)
            return true
        }

        return false
    }

    fun shouldBlockNavigation(
        url: String,
        activeProvider: StreamProvider,
        enabled: Boolean
    ): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return true
        val scheme = uri.scheme?.lowercase().orEmpty()

        // Always block intent://, market://, tel:, sms:, custom app launches
        if (scheme !in ALLOWED_SCHEMES) {
            recordBlockedEvent(url)
            return true
        }
        if (!enabled) return false

        val host = uri.host?.lowercase().orEmpty()
        if (host.isEmpty()) return false

        if (isProviderHost(host, activeProvider)) return false
        if (SAFE_AUTH_OR_PLAYER_HOSTS.any { host == it || host.endsWith(".$it") }) return false

        // Block any top-level navigation redirecting away from the active embed host
        recordBlockedEvent(host)
        return true
    }

    private fun isProviderHost(host: String, provider: StreamProvider): Boolean {
        return provider.allowedMediaHosts.any { allowed ->
            val lower = allowed.lowercase()
            host == lower || host.endsWith(".$lower")
        }
    }

    companion object {
        private val ALLOWED_SCHEMES = setOf("http", "https", "about")

        private val MEDIA_EXTENSIONS = listOf(
            ".m3u8", ".mp4", ".m4s", ".ts", ".webm", ".mpd", ".vtt", ".srt", ".key"
        )

        private val SAFE_AUTH_OR_PLAYER_HOSTS = setOf(
            "cloudflare.com", "cdnjs.cloudflare.com", "jsdelivr.net",
            "googleapis.com", "gstatic.com", "youtube.com", "youtu.be",
            "jwplatform.com", "jwpcdn.com", "plyr.io"
        )

        private val BLOCKED_DOMAINS = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "popads.net", "popcash.net", "propellerads.com",
            "propu.sh", "adsterra.com", "adsterratech.com", "profitablegatecpm.com",
            "exoclick.com", "exosrv.com", "juicyads.com", "trafficjunky.com",
            "hilltopads.net", "clickadu.com", "admaven.com", "ad-maven.com",
            "richpush.co", "pushame.com", "monetag.com", "onclkds.com",
            "acscdn.com", "alwingulla.com", "taboola.com", "outbrain.com",
            "mgid.com", "revcontent.com", "bet365.com", "1xbet.com",
            "yandex.ru", "mc.yandex.ru", "histats.com", "statcounter.com",
            "whos.amung.us", "amung.us", "shorte.st", "adf.ly", "ouo.io",
            "cloudfront.net.ad", "cdn77.ad", "track.ad", "redirect.ad"
        )

        private val AD_URL_KEYWORDS = listOf(
            "/popunder", "popunder.js", "/adserver", "/pagead/", "vast.xml",
            "vpaid", "/banner_ad", "clicktrack", "affiliate_id=", "adsense",
            "doubleclick", "adnxs", "pubmatic", "rubiconproject", "criteo",
            "openx.net", "smartadserver", "realsrv.com", "betteradsystem",
            "highperformanceformat", "topcreativeformat"
        )

        /**
         * Lightweight JS injected after page load to neutralize popups, pop-unders,
         * and floating ad overlays without touching native <video> or player controls.
         */
        val AD_CLEANUP_JS = """
            (function() {
              try {
                window.open = function() { return null; };
                if (window.top !== window.self) {
                  // Keep normal iframe behavior while blocking popup calls
                }
                const adSelectors = [
                  'ins.adsbygoogle',
                  '[id*="ad-overlay"]',
                  '[class*="ad-overlay"]',
                  '[class*="popunder"]',
                  '[class*="floating-banner"]',
                  '[id*="popup-banner"]',
                  'a[target="_blank"][href*="ad"]',
                  'iframe[src*="doubleclick"]',
                  'iframe[src*="googlesyndication"]',
                  'iframe[src*="adsterra"]',
                  'iframe[src*="popads"]'
                ];
                function cleanAds() {
                  adSelectors.forEach(function(sel) {
                    document.querySelectorAll(sel).forEach(function(el) {
                      if (!el.querySelector('video')) {
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('pointer-events', 'none', 'important');
                      }
                    });
                  });
                  // Neutralize invisible full-screen clickjack overlays that lack video controls
                  document.querySelectorAll('div, a').forEach(function(el) {
                    const style = window.getComputedStyle(el);
                    const z = parseInt(style.zIndex || '0', 10);
                    if (z > 99999 && !el.querySelector('video') && el.tagName === 'A' && el.target === '_blank') {
                      el.style.setProperty('display', 'none', 'important');
                    }
                  });
                }
                cleanAds();
                if (!window.__cineVaultObserver) {
                  window.__cineVaultObserver = new MutationObserver(cleanAds);
                  window.__cineVaultObserver.observe(document.documentElement || document.body, {
                    childList: true,
                    subtree: true
                  });
                }
              } catch (e) {}
            })();
        """.trimIndent()

        val FULLSCREEN_FIT_JS = """
            (function() {
              try {
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                  meta = document.createElement('meta');
                  meta.name = 'viewport';
                  if (document.head) document.head.appendChild(meta);
                }
                if (meta) {
                  meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';
                }
                var styleId = '__cinevault_fit_style';
                if (!document.getElementById(styleId)) {
                  var st = document.createElement('style');
                  st.id = styleId;
                  st.textContent = 'html, body { width: 100% !important; height: 100% !important; min-height: 100vh !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; background: #000 !important; } iframe, video { max-width: 100% !important; max-height: 100% !important; }';
                  (document.head || document.documentElement).appendChild(st);
                }
                window.dispatchEvent(new Event('resize'));
              } catch (e) {}
            })();
        """.trimIndent()

        fun buildSeekJs(deltaSeconds: Int): String = """
            (function() {
              try {
                function findVideos(doc) {
                  var list = Array.prototype.slice.call(doc.querySelectorAll('video'));
                  doc.querySelectorAll('iframe').forEach(function(fr) {
                    try {
                      if (fr.contentDocument) {
                        list = list.concat(findVideos(fr.contentDocument));
                      }
                    } catch (e) {}
                  });
                  return list;
                }
                var videos = findVideos(document);
                if (videos.length > 0) {
                  videos.forEach(function(v) {
                    var target = Math.max(0, (v.currentTime || 0) + ($deltaSeconds));
                    if (!isNaN(v.duration) && v.duration > 0) {
                      target = Math.min(v.duration - 1, target);
                    }
                    v.currentTime = target;
                  });
                  return 'ok';
                }
                return 'no_video';
              } catch (e) {
                return 'err';
              }
            })();
        """.trimIndent()

        fun buildSeekToJs(targetSeconds: Long): String = """
            (function() {
              try {
                function findVideos(doc) {
                  var list = Array.prototype.slice.call(doc.querySelectorAll('video'));
                  doc.querySelectorAll('iframe').forEach(function(fr) {
                    try {
                      if (fr.contentDocument) {
                        list = list.concat(findVideos(fr.contentDocument));
                      }
                    } catch (e) {}
                  });
                  return list;
                }
                var videos = findVideos(document);
                if (videos.length > 0) {
                  var sought = false;
                  videos.forEach(function(v) {
                    var target = Math.max(0, $targetSeconds);
                    if (!isNaN(v.duration) && v.duration > 0) {
                      target = Math.min(v.duration - 2, target);
                    }
                    if (target >= 0) {
                      v.currentTime = target;
                      sought = true;
                    }
                  });
                  return sought ? 'ok' : 'no_video';
                }
                return 'no_video';
              } catch (e) {
                return 'err';
              }
            })();
        """.trimIndent()

        val EXTRACT_PLAYBACK_STATE_JS = """
            (function() {
              try {
                function findVideos(doc) {
                  var list = Array.prototype.slice.call(doc.querySelectorAll('video'));
                  doc.querySelectorAll('iframe').forEach(function(fr) {
                    try {
                      if (fr.contentDocument) {
                        list = list.concat(findVideos(fr.contentDocument));
                      }
                    } catch (e) {}
                  });
                  return list;
                }
                var videos = findVideos(document);
                if (videos.length === 0) return 'none';
                var best = videos[0];
                for (var i = 1; i < videos.length; i++) {
                  var v = videos[i];
                  if ((v.duration || 0) > (best.duration || 0) || (v.currentTime || 0) > (best.currentTime || 0)) {
                    best = v;
                  }
                }
                var t = Math.floor(best.currentTime || 0);
                var ms = Math.floor((best.currentTime || 0) * 1000);
                var d = (!isNaN(best.duration) && isFinite(best.duration)) ? Math.floor(best.duration) : 0;
                var p = Boolean(best.paused);
                return JSON.stringify({ t: t, ms: ms, d: d, p: p });
              } catch (e) {
                return 'none';
              }
            })();
        """.trimIndent()

        fun buildQualityHintJs(targetHeightPx: Int): String = """
            (function() {
              try {
                var target = $targetHeightPx;
                function applyInWindow(win) {
                  var applied = false;
                  try {
                    if (typeof win.jwplayer === 'function') {
                      var jw = win.jwplayer();
                      if (jw && typeof jw.getQualityLevels === 'function' && typeof jw.setCurrentQuality === 'function') {
                        var levels = jw.getQualityLevels() || [];
                        if (target <= 0) {
                          jw.setCurrentQuality(0);
                          applied = true;
                        } else {
                          var bestIdx = -1;
                          var bestDiff = 99999;
                          for (var i = 0; i < levels.length; i++) {
                            var h = levels[i].height || parseInt((levels[i].label || '').replace(/\D/g, ''), 10) || 0;
                            if (h > 0 && Math.abs(h - target) < bestDiff) {
                              bestDiff = Math.abs(h - target);
                              bestIdx = i;
                            }
                          }
                          if (bestIdx >= 0) {
                            jw.setCurrentQuality(bestIdx);
                            applied = true;
                          }
                        }
                      }
                    }
                  } catch (e) {}
                  try {
                    var plyrInst = win.player || (win.__plyr);
                    if (plyrInst && plyrInst.options && Array.isArray(plyrInst.options.quality && plyrInst.options.quality.options)) {
                      if (target > 0) {
                        plyrInst.quality = target;
                        applied = true;
                      }
                    }
                  } catch (e) {}
                  try {
                    var hlsInst = win.hls || win.__hls;
                    if (hlsInst && Array.isArray(hlsInst.levels) && hlsInst.levels.length > 0) {
                      if (target <= 0) {
                        hlsInst.currentLevel = -1;
                        applied = true;
                      } else {
                        var hBest = -1;
                        var hDiff = 99999;
                        for (var j = 0; j < hlsInst.levels.length; j++) {
                          var lh = hlsInst.levels[j].height || 0;
                          if (lh > 0 && Math.abs(lh - target) < hDiff) {
                            hDiff = Math.abs(lh - target);
                            hBest = j;
                          }
                        }
                        if (hBest >= 0) {
                          hlsInst.currentLevel = hBest;
                          applied = true;
                        }
                      }
                    }
                  } catch (e) {}
                  try {
                    if (target > 0 && win.document) {
                      var selectors = [
                        '[data-quality="' + target + '"]',
                        '[data-value="' + target + '"]',
                        'button[aria-label*="' + target + 'p"]'
                      ];
                      selectors.forEach(function(sel) {
                        var btn = win.document.querySelector(sel);
                        if (btn && typeof btn.click === 'function') {
                          btn.click();
                          applied = true;
                        }
                      });
                    }
                  } catch (e) {}
                  try {
                    if (win.document) {
                      var frames = win.document.querySelectorAll('iframe');
                      for (var f = 0; f < frames.length; f++) {
                        try {
                          if (frames[f].contentWindow) {
                            if (applyInWindow(frames[f].contentWindow)) applied = true;
                          }
                        } catch (e) {}
                      }
                    }
                  } catch (e) {}
                  return applied;
                }
                return applyInWindow(window) ? 'applied' : 'hinted';
              } catch (e) {
                return 'err';
              }
            })();
        """.trimIndent()

        fun buildAudioBoostJs(boostPercent: Int): String {
            val clamped = boostPercent.coerceIn(100, 200)
            val gainValue = clamped / 100.0
            return """
                (function() {
                  try {
                    var targetGain = $gainValue;
                    var isBoosted = $clamped > 100;
                    var resultMode = 'none';
                    function processWindow(win) {
                      try {
                        var doc = win.document;
                        if (!doc) return;
                        var mediaList = doc.querySelectorAll('video, audio');
                        mediaList.forEach(function(el) {
                          try {
                            el.volume = 1.0;
                            if (isBoosted && el.muted) {
                              el.muted = false;
                            }
                            if (resultMode === 'none') resultMode = 'volume_maxed';
                            var src = el.currentSrc || el.src || '';
                            var canWebAudio = false;
                            try {
                              if (el.crossOrigin === 'anonymous') {
                                canWebAudio = true;
                              } else if (src) {
                                var parsed = new URL(src, win.location.href);
                                if (parsed.protocol === 'blob:' || parsed.origin === win.location.origin) {
                                  canWebAudio = true;
                                }
                              }
                            } catch (e) {}
                            if (canWebAudio && (win.AudioContext || win.webkitAudioContext)) {
                              if (!el.__cineVaultAudioCtx) {
                                var Ctx = win.AudioContext || win.webkitAudioContext;
                                var ctx = new Ctx();
                                var source = ctx.createMediaElementSource(el);
                                var gainNode = ctx.createGain();
                                source.connect(gainNode);
                                gainNode.connect(ctx.destination);
                                el.__cineVaultAudioCtx = ctx;
                                el.__cineVaultGainNode = gainNode;
                              }
                              if (el.__cineVaultAudioCtx && el.__cineVaultAudioCtx.state === 'suspended') {
                                el.__cineVaultAudioCtx.resume().catch(function() {});
                              }
                              if (el.__cineVaultGainNode) {
                                el.__cineVaultGainNode.gain.value = targetGain;
                                resultMode = 'gain_applied';
                              }
                            }
                          } catch (e) {}
                        });
                        doc.querySelectorAll('iframe').forEach(function(fr) {
                          try {
                            if (fr.contentWindow) processWindow(fr.contentWindow);
                          } catch (e) {}
                        });
                      } catch (e) {}
                    }
                    processWindow(window);
                    return resultMode;
                  } catch (e) {
                    return 'err';
                  }
                })();
            """.trimIndent()
        }
    }
}
