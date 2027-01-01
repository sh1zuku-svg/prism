/**
 * Prism Example Plugin — Demo Online Selector + Playlist + Storage
 *
 * Install in Prism:
 *   Extensions & Plugins -> "+" -> paste raw URL to this file
 *
 * Demonstrates:
 *   1. Safe startup (app ready / window.appready)
 *   2. Card button injection (.full-start__buttons)
 *   3. Multi-step native selection (Lampa.Select.show)
 *   4. Persistent user preference (Lampa.Storage)
 *   5. Launching Media3 FFmpeg player with a playlist (Lampa.Player.play)
 */
(function () {
    'use strict';

    var PLUGIN_KEY = 'prism_demo_plugin_v1';
    var STORAGE_QUALITY_KEY = 'prism_demo_preferred_quality';

    function startPlugin() {
        if (window[PLUGIN_KEY]) return;
        window[PLUGIN_KEY] = true;

        Lampa.Listener.follow('full', function (e) {
            if (e.type !== 'complite') return;
            var card = (e.data && e.data.movie) || (e.object && e.object.movie);
            var render = e.object && e.object.activity && e.object.activity.render
                ? e.object.activity.render()
                : null;
            if (!card || !render || !render.length) return;

            var btn = $('<div class="full-start__button selector"><span>Demo Prism</span></div>');
            btn.on('hover:enter', function () {
                openSourcePicker(card);
            });

            var container = render.find('.full-start__buttons');
            if (!container.length) container = render.find('.full-start-new__buttons');
            container.append(btn);
        });
    }

    function openSourcePicker(card) {
        var title = card.title || card.name || 'Demo Video';
        var preferred = Lampa.Storage.get(STORAGE_QUALITY_KEY, '1080p');

        // Public Big Buck Bunny / Sintel sample streams for quick player testing
        var streams = [
            {
                title: 'Big Buck Bunny (1080p HLS)',
                subtitle: 'Adaptive stream • MP4/HLS demo',
                quality: '1080p',
                selected: preferred === '1080p',
                url: 'https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8'
            },
            {
                title: 'Sintel Trailer (720p MP4)',
                subtitle: 'Direct HTTP stream',
                quality: '720p',
                selected: preferred === '720p',
                url: 'https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4'
            },
            {
                title: 'Показать метаданные карточки',
                subtitle: 'Пример Lampa.Modal.open + Lampa.Noty.show',
                isInfo: true
            }
        ];

        Lampa.Select.show({
            title: title + ' • Demo',
            items: streams,
            onSelect: function (item) {
                if (item.isInfo) {
                    Lampa.Noty.show('TMDB #' + card.id + ' (' + (card.method || 'movie') + ')');
                    Lampa.Modal.open({
                        title: title,
                        html: $(
                            '<div>' +
                                'TMDB ID: ' + card.id +
                                ' | IMDb: ' + (card.imdb_id || '—') +
                                ' | Rating: ' + (card.vote_average || '—') +
                            '</div>'
                        )
                    });
                    return;
                }

                if (item.quality) {
                    Lampa.Storage.set(STORAGE_QUALITY_KEY, item.quality);
                }

                var playlist = streams
                    .filter(function (s) { return !!s.url; })
                    .map(function (s, idx) {
                        return {
                            title: title + ' — ' + s.title,
                            url: s.url,
                            season: 1,
                            episode: idx + 1
                        };
                    });

                Lampa.Player.playlist(playlist);
                Lampa.Player.play({
                    title: title + ' — ' + item.title,
                    url: item.url,
                    playlist: playlist
                });
            }
        });
    }

    if (window.appready) {
        startPlugin();
    } else {
        Lampa.Listener.follow('app', function (e) {
            if (e.type === 'ready') startPlugin();
        });
    }
})();
