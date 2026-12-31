// What happens when the user starts a video, for both engines (media_controls.js runs it in every frame): the video
// goes fullscreen and plays with sound, each while its setting is on (the command 'auto:<fullscreen><sound>', 1 or 0;
// both are off until the app tells). Only a play that follows a click, a key or a media key of the remote counts, so
// media that start by themselves are left alone, and so are ads (short, or marked by the player): the film after the
// ad gets it. A video the user muted stays muted.
// api: isFullscreen(m), inFullscreen(m) (something already is), askGesture() (the app gives the page a key press, as
// pages may go fullscreen, and give a video that started without a gesture its sound, only right after one),
// changed() (report again), note(text) (a line for the log of videos, VideoLog.kt).
function tvBroMediaStart(api) {
    var GESTURE_MS = 20000;      // from the click to the play: players load first
    var AFTER_AD_MS = 15000;     // from an ad to the film
    var AD_SECONDS = 60;         // the same limit as PlayerChoice.MIN_DURATION
    var GESTURE_KEY = 'Pause';   // (keyCode 19; the lock keys are no gesture for Chromium)
    var AD_PLAYERS = '.jw-flag-ads, .vjs-ad-playing, .ad-showing, .ima-ad-container';
    // the elements players put in fullscreen themselves, with their own controls and subtitles
    var PLAYERS = '.jwplayer, .video-js, .plyr, .flowplayer, .dplayer, .art-video-player, .shaka-video-container, .mejs__container';

    var wantFullscreen = false;
    var wantSound = false;
    var intent = null;           // the user started something: {until, x, y (null: not by a click)}
    var gestureAt = -1e9;
    var started = null;          // the video that began to play after it
    var waiting = null;          // {act, until}: waits for the key press of the app
    var userMuted = false;
    var soundTried = new WeakMap();  // video -> its source when the sound was turned on
    var soundSince = new WeakMap();  // video -> since when it plays with sound
    var played = new WeakMap();      // video -> the source it played already
    var pausedAt = new WeakMap();
    var held = null;             // {el, m, box, misses}: what this script put in fullscreen for the video m
    var watched = null;          // {m, time, frames, still}: the video in fullscreen, for the log
    var watchTimer = null;

    function now() { return performance.now(); }
    function source(m) { return m.currentSrc || 'stream'; }
    function isQuiet(m) { return m.muted || m.volume === 0; }
    function isAd(m) {
        return (isFinite(m.duration) && m.duration < AD_SECONDS) || !!m.closest(AD_PLAYERS);
    }
    function fillsFrame(m) {
        var w = m.ownerDocument.defaultView;
        var r = m.getBoundingClientRect();
        return !!w && w !== w.parent && r.width >= w.innerWidth * 0.9 && r.height >= w.innerHeight * 0.8;
    }

    function onGesture(e) {
        if (!e.isTrusted) return;
        if (e.type == 'keydown' || e.type == 'keyup') {
            if (e.key == GESTURE_KEY || e.keyCode == 19) {
                // the key press of the app: not for the page
                if (!waiting) return;
                e.stopImmediatePropagation();
                e.preventDefault();
                if (e.type == 'keyup') {
                    waiting = null;
                    return;
                }
                var act = now() < waiting.until && waiting.act;
                waiting.act = null;
                if (act) act();
                return;
            }
            if (e.type == 'keyup') return;
            gestureAt = now();
            if (e.key != 'Enter' && e.key != ' ' && e.key != 'k' && e.key != 'MediaPlayPause') return;
        }
        gestureAt = now();
        intent = { until: now() + GESTURE_MS, x: null, y: null };
        // (Enter on a button makes a click without a position)
        if (e.type == 'click' && (e.clientX || e.clientY)) {
            intent.x = e.clientX;
            intent.y = e.clientY;
        }
    }

    // a click elsewhere in the page can start a silent video in its background
    function onPlayer(m) {
        if (!intent || intent.x === null || fillsFrame(m)) return true;
        var r = m.getBoundingClientRect();
        return intent.x >= r.left && intent.x <= r.right && intent.y >= r.top && intent.y <= r.bottom;
    }

    function onMediaEvent(m, type) {
        if (m.tagName != 'VIDEO') return;
        if (type == 'pause') pausedAt.set(m, now());
        if (type == 'volumechange') onVolume(m);
        if (type == 'play') {
            // players pause while the user moves along the timeline: that starts nothing
            var goesOn = played.get(m) === source(m) && m.currentTime > 1 &&
                (m.seeking || now() - (pausedAt.get(m) || -1e9) < 700);
            if (intent && now() < intent.until && !goesOn) started = m;
        }
        if (!m.paused && m.readyState > 1) played.set(m, source(m));
        if (m.paused || isQuiet(m)) soundSince.delete(m);
        else if (!soundSince.has(m)) soundSince.set(m, now());
        judge(m);
    }

    // muted right after a click or a key while it played with sound: the user did it
    function onVolume(m) {
        if (!isQuiet(m)) userMuted = false;
        else if (soundSince.has(m) && now() - soundSince.get(m) > 1000 && now() - gestureAt < 1500) userMuted = true;
    }

    function judge(m) {
        var full = api.isFullscreen(m);
        if (full && m.tagName == 'VIDEO') watch(m);
        if (m !== started && !full) return;
        if (m.paused || m.ended || document.visibilityState != 'visible' || isNaN(m.duration)) return;
        if (isAd(m)) {
            if (m === started && intent) intent.until = now() + AFTER_AD_MS;
            return;
        }
        if (m === started) {
            started = null;
            var valid = intent && now() < intent.until;
            var background = !full && isQuiet(m) && !onPlayer(m);
            if (!valid || background) return;
            intent = null;
            begin(m, !full && fullscreenTarget(m));
        } else {
            begin(m, null);
        }
    }

    // the sound first: going fullscreen may use the gesture up
    function begin(m, el) {
        var sound = needsSound(m);
        if (!sound && !el) return;
        withGesture(m, function() {
            if (sound) setSound(m);
            if (el && !m.paused) request(el, m);
        });
    }

    function withGesture(m, act) {
        var w = m.ownerDocument.defaultView;
        var activation = w.navigator.userActivation;
        if (activation ? activation.isActive : now() - gestureAt < 4500) {
            act();
            return;
        }
        var mine = waiting = { act: act, until: now() + 2000 };
        w.focus();
        api.askGesture();
        // no key press came (another engine, a page without the focus): as far as it goes without one
        setTimeout(function() {
            var act = mine.act;
            mine.act = null;
            if (waiting === mine) waiting = null;
            if (act) act();
        }, 1000);
    }

    // once for each video: a site that mutes it again is not fought, the remote offers the sound (soundOffered)
    function needsSound(m) {
        if (!wantSound || soundTried.get(m) === source(m)) return false;
        soundTried.set(m, source(m));
        return isQuiet(m) && !userMuted;
    }

    function setSound(m) {
        var playing = !m.paused;
        m.muted = false;
        // the volume is the TV's: only a player at zero is raised
        if (m.volume === 0) m.volume = 1;
        if (playing && m.paused) {
            // the engine lets this page play only without sound for now
            m.muted = true;
            var p = m.play();
            if (p && p.catch) p.catch(function() {});
        }
        api.changed();
    }

    // the element to put in fullscreen, null for none
    function fullscreenTarget(m) {
        var doc = m.ownerDocument;
        var r = m.getBoundingClientRect();
        if (!wantFullscreen || !doc.fullscreenEnabled || api.inFullscreen(m) || r.width < 200 || r.height < 110) return null;
        // the player of a site, the whole frame of an embedded player, else the video by itself: all keep its shape
        return m.closest(PLAYERS) || (fillsFrame(m) ? doc.documentElement : m);
    }

    function request(el, m) {
        if (api.inFullscreen(m)) return;
        var box = m.getBoundingClientRect();
        function hold(target) { held = { el: target, m: m, box: box, misses: 0 }; }
        var p = el.requestFullscreen();
        if (!p || !p.then) return;
        p.then(function() { hold(el); }, function() {
            if (el === m) return;
            var again = m.requestFullscreen();
            if (again && again.then) again.then(function() { hold(m); }, function() {});
        });
    }

    function isShown(el) {
        if (!el.isConnected) return false;
        var r = el.getBoundingClientRect();
        return r.width > 0 && r.height > 0 && el.ownerDocument.defaultView.getComputedStyle(el).visibility != 'hidden';
    }

    // another video that plays where the one in fullscreen was: players change the element (an intro or an ad, then
    // the film), and the one in fullscreen would stay there black
    function successor() {
        var b = held.box;
        var list = held.el.ownerDocument.querySelectorAll('video');
        for (var i = 0; i < list.length; i++) {
            var n = list[i];
            if (n === held.m || held.el.contains(n) || n.paused || n.ended || !isShown(n)) continue;
            var r = n.getBoundingClientRect();
            var x = r.left + r.width / 2, y = r.top + r.height / 2;
            if (r.width >= 200 && r.height >= 110 && x >= b.left && x <= b.right && y >= b.top && y <= b.bottom) return n;
        }
        return null;
    }

    // only what this script put in fullscreen is taken out of it again
    function follow() {
        var doc = held.el.ownerDocument;
        if (doc.fullscreenElement !== held.el) {
            held = null;
            return;
        }
        var hidden = !isShown(held.el);
        var next = hidden || held.m.paused ? successor() : null;
        // (twice: players hide and pause for a moment when they change the quality)
        if (!hidden && !next) held.misses = 0;
        else if (++held.misses >= 2) {
            held = null;
            api.note(next ? 'page changed its video element: followed' : 'page hid its video: left fullscreen');
            // (without another video it may show this one again, after an ad)
            intent = { until: now() + AFTER_AD_MS, x: null, y: null };
            started = next;
            doc.exitFullscreen().then(function() { if (next) judge(next); }, function() {});
        }
    }

    function watch(m) {
        if (!watched || watched.m !== m) watched = { m: m, time: m.currentTime, frames: -1, still: 0 };
        if (!watchTimer) watchTimer = setInterval(tick, 1000);
    }

    function tick() {
        if (held) follow();
        if (!held && !(watched && api.isFullscreen(watched.m))) {
            clearInterval(watchTimer);
            watchTimer = watched = null;
            return;
        }
        var m = watched && watched.m;
        if (!m || m.paused || !m.getVideoPlaybackQuality) return;
        // the time goes on and no new pictures come: the decoder or the page, the log tells which
        var frames = m.getVideoPlaybackQuality().totalVideoFrames;
        var moves = m.currentTime - watched.time > 0.3;
        watched.still = moves && frames === watched.frames ? watched.still + 1 : 0;
        if (watched.still == 4) {
            api.note('sound without new pictures at ' + Math.round(m.currentTime) + ' s, ' + m.videoWidth + 'x' + m.videoHeight +
                (isShown(m) ? '' : ', hidden by the page'));
        }
        watched.time = m.currentTime;
        watched.frames = frames;
    }

    function onError(e) {
        var m = e.target;
        if (!m || m.tagName != 'VIDEO' || !m.error || !m.currentSrc) return;
        api.note('site player error ' + m.error.code + ' ' + String(m.error.message || '').slice(0, 60).replace(/https?:\S+/g, ''));
    }

    return {
        listen: function(w) {
            ['click', 'keydown', 'keyup'].forEach(function(type) { w.addEventListener(type, onGesture, true); });
            w.addEventListener('error', onError, true);
        },
        onMediaEvent: onMediaEvent,
        // a play of the media keys of the remote
        onCommand: function() { intent = { until: now() + GESTURE_MS, x: null, y: null }; },
        configure: function(flags) {
            wantFullscreen = flags.charAt(0) == '1';
            wantSound = flags.charAt(1) == '1';
        },
        // the user asked for the sound with the remote
        unmute: function(m) {
            userMuted = false;
            withGesture(m, function() { setSound(m); });
        },
        // it plays in fullscreen without sound and the user did not mute it
        soundOffered: function(m) {
            return wantSound && m.tagName == 'VIDEO' && !m.paused && isQuiet(m) && !userMuted &&
                soundTried.get(m) === source(m) && api.isFullscreen(m) && !isAd(m);
        },
        mutedByUser: function(m) { return userMuted && isQuiet(m); }
    };
}
