package com.xmankevin.lightspot.util.video

/**
 * B 站外链播放器在 WebView 内「点画面暂停后，再点画面无法恢复」的修补脚本。
 *
 * 须在 [player.bilibili.com] 顶层文档执行（directUrl），iframe 嵌套场景无法跨域访问 `<video>`。
 */
object BilibiliPlayerTapFix {
    val installScript: String = """
        (function() {
          if (window.__lightspotBiliTapFix) return;
          window.__lightspotBiliTapFix = 1;
          function isControlTarget(node) {
            if (!node || !node.closest) return false;
            return !!node.closest(
              '.bpx-player-control-entity,' +
              '.bpx-player-ctrl-btn,' +
              '.bpx-player-sending-bar,' +
              '.bpx-player-top-wrap,' +
              '.bilibili-player-video-control-wrap'
            );
          }
          function rootNode() {
            return document.querySelector('.bpx-player-primary-area')
              || document.querySelector('.bpx-player-video-area')
              || document.querySelector('.bilibili-player-area')
              || document.body;
          }
          function resumeIfPaused(ev) {
            if (isControlTarget(ev.target)) return;
            var video = document.querySelector('video');
            if (!video || !video.paused) return;
            ev.preventDefault();
            ev.stopPropagation();
            var p = video.play();
            if (p && p.catch) p.catch(function() {});
          }
          function bind() {
            var root = rootNode();
            if (!root || root.__lightspotBiliTapBound) return;
            root.__lightspotBiliTapBound = 1;
            root.addEventListener('click', resumeIfPaused, true);
          }
          bind();
          if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', bind);
          }
          try {
            new MutationObserver(bind).observe(document.documentElement, {
              childList: true,
              subtree: true
            });
          } catch (e) {}
        })();
    """.trimIndent()
}
