package com.example.ui.browser

import org.json.JSONObject

/**
 * JavaScript injected into the in-app browser. All results come back through the `RavenBridge`
 * JavaScript interface. Nothing is sent anywhere else and no page content is stored except the
 * short label/locator chosen from the copied element.
 */
object ManualBrowserScripts {
  const val BRIDGE_NAME = "RavenBridge"

  private const val HELPERS =
    """
    function __rvStable(v){ return !!v && v.length <= 64 && !/:/.test(v) && !/\d{4,}/.test(v); }
    function __rvSeg(e){
      var t = e.tagName.toLowerCase(); var p = e.parentElement; if (!p) return t;
      var same = Array.prototype.filter.call(p.children, function(c){ return c.tagName === e.tagName; });
      return same.length > 1 ? t + ':nth-of-type(' + (same.indexOf(e) + 1) + ')' : t;
    }
    function __rvPath(el){
      var parts = []; var e = el; var depth = 0;
      while (e && e.nodeType === 1 && e !== document.body && depth < 10) {
        if (e !== el && e.id && __rvStable(e.id)) { parts.unshift('#' + CSS.escape(e.id)); return parts.join(' > '); }
        parts.unshift(__rvSeg(e)); e = e.parentElement; depth++;
      }
      return (e === document.body ? 'body > ' : '') + parts.join(' > ');
    }
    function __rvLabel(el){
      var a = el.getAttribute('aria-label'); if (a && !/\d/.test(a)) return a.trim();
      var lb = el.getAttribute('aria-labelledby');
      if (lb) { var l = document.getElementById(lb); if (l && l.innerText) return l.innerText.trim(); }
      var e = el;
      for (var i = 0; i < 4 && e; i++) {
        var sib = e.previousElementSibling;
        while (sib) {
          var t = (sib.innerText || '').trim();
          if (t && t.length < 80 && !/\d{2,}/.test(t)) return t;
          sib = sib.previousElementSibling;
        }
        e = e.parentElement;
      }
      return null;
    }
    function __rvDescribe(el, text){
      var attrs = {};
      for (var i = 0; i < el.attributes.length; i++) {
        var at = el.attributes[i];
        if (/^(data-|aria-label|name$|itemprop$|role$)/.test(at.name) && at.value.length <= 100) attrs[at.name] = at.value;
      }
      return { tag: el.tagName.toLowerCase(), id: el.id || null, attributes: attrs, cssPath: __rvPath(el),
               labelText: __rvLabel(el), copiedText: text || '', pageUrl: location.href };
    }
    function __rvFindByText(text){
      var needle = (text || '').trim(); if (!needle) return null;
      var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
      var best = null; var n;
      while ((n = walker.nextNode())) {
        var t = (n.textContent || '').trim(); if (!t) continue;
        if (t === needle) return n.parentElement;
        if (!best && t.indexOf(needle) >= 0) best = n.parentElement;
      }
      if (best) return best;
      var all = document.body.querySelectorAll('*');
      for (var i = all.length - 1; i >= 0; i--) {
        if ((all[i].innerText || '').trim() === needle) return all[i];
      }
      return null;
    }
    """

  /** Arms the magic wand: reports the element behind the next copy. Idempotent per page. */
  val CAPTURE =
    """
    (function(){
      $HELPERS
      window.__ravenFindByText = function(text){
        var el = __rvFindByText(text);
        $BRIDGE_NAME.onCopied(JSON.stringify(el ? __rvDescribe(el, text) : { copiedText: text, pageUrl: location.href, notFound: true }));
      };
      if (window.__ravenWandArmed) return; window.__ravenWandArmed = true;
      document.addEventListener('copy', function(){
        try {
          var sel = window.getSelection(); var text = sel ? sel.toString().trim() : '';
          if (!text || !sel.rangeCount) { $BRIDGE_NAME.onCopied(JSON.stringify({ copiedText: '', pageUrl: location.href })); return; }
          var c = sel.getRangeAt(0).commonAncestorContainer;
          var el = c.nodeType === 1 ? c : c.parentElement;
          $BRIDGE_NAME.onCopied(JSON.stringify(__rvDescribe(el, text)));
        } catch (e) {}
      }, true);
    })();
    """.trimIndent()

  /**
   * Watches for the saved balance. It checks immediately, again when the DOM changes (late login,
   * single-page apps), and on a light interval. Once found it keeps reporting changes so an already
   * open browser stays in sync; a new page injects a fresh monitor.
   */
  fun locate(locatorJson: String): String =
    """
    (function(){
      var loc = $locatorJson;
      if (!loc || ((!loc.selectors || loc.selectors.length === 0) && !loc.labelText)) return;
      if (window.__ravenBalanceMonitor) window.__ravenBalanceMonitor.stop();
      var amount = /[-−(]?\s*[${'$'}€£¥]?\s*\d[\d,.]*/;
      var lastReport = null;
      var timer = null;
      var interval = null;
      var observer = null;
      function textOf(el){ return ((el && (el.innerText || el.textContent)) || '').trim(); }
      function visible(el){
        if (!el || !el.getClientRects || el.getClientRects().length === 0) return false;
        var s = window.getComputedStyle(el);
        return !!s && s.visibility !== 'hidden' && s.display !== 'none' &&
          (s.opacity === '' || parseFloat(s.opacity) > 0);
      }
      function usable(el){
        if (!visible(el)) return false;
        var t = textOf(el);
        return !!t && t.length <= 80 && /\d/.test(t) && amount.test(t);
      }
      function viaSelectors(){
        var selectors = loc.selectors || [];
        for (var i = 0; i < selectors.length; i++) {
          try {
            var els = document.querySelectorAll(selectors[i]);
            for (var j = 0; j < els.length && j < 14; j++) {
              if (usable(els[j])) return els[j];
            }
          } catch (e) {}
        }
        return null;
      }
      function viaLabel(){
        var label = (loc.labelText || '').trim().toLowerCase(); if (!label) return null;
        var all = document.body ? document.body.querySelectorAll('*') : [];
        for (var i = 0; i < all.length; i++) {
          var el = all[i];
          if (el.children.length > 0 || textOf(el).toLowerCase() !== label) continue;
          var scope = el;
          for (var up = 0; up < 3 && scope; up++) {
            scope = scope.parentElement; if (!scope) break;
            var leaves = scope.querySelectorAll('*');
            for (var j = 0; j < leaves.length; j++) {
              var leaf = leaves[j];
              if (leaf.children.length > 0 || leaf === el || !usable(leaf)) continue;
              return leaf;
            }
          }
        }
        return null;
      }
      function attempt(){
        var el = viaSelectors() || viaLabel();
        if (!el) return;
        var text = textOf(el);
        if (!text || text === lastReport) return;
        lastReport = text;
        $BRIDGE_NAME.onBalanceText(text);
      }
      function schedule(){
        clearTimeout(timer);
        timer = setTimeout(attempt, 300);
      }
      function start(){
        attempt();
        if (document.documentElement) {
          observer = new MutationObserver(schedule);
          observer.observe(document.documentElement, {
            subtree: true,
            childList: true,
            characterData: true,
            attributes: true,
            attributeFilter: ['class', 'style', 'hidden', 'aria-hidden']
          });
        }
        interval = setInterval(attempt, 2000);
      }
      window.__ravenBalanceMonitor = {
        stop: function(){
          clearTimeout(timer);
          if (interval) {
            clearInterval(interval);
            interval = null;
          }
          if (observer) {
            observer.disconnect();
            observer = null;
          }
        }
      };
      if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', start, { once: true });
      } else {
        start();
      }
    })();
    """.trimIndent()

  /** Watches the SimpleFIN Bridge site for a setup token (base64 of an https claim URL). */
  val SIMPLEFIN_TOKEN_WATCH =
    """
    (function(){
      if (window.__ravenSf) return; window.__ravenSf = true;
      var re = /aHR0cHM6Ly[A-Za-z0-9+\/=]{16,}/;
      function scan(){
        var text = document.body ? document.body.innerText : '';
        var inputs = Array.prototype.map.call(document.querySelectorAll('input,textarea'), function(i){ return i.value; }).join(' ');
        var m = re.exec(text + ' ' + inputs);
        if (m) { $BRIDGE_NAME.onSetupToken(m[0]); return true; }
        return false;
      }
      document.addEventListener('copy', function(){
        var m = re.exec(String(window.getSelection())); if (m) $BRIDGE_NAME.onSetupToken(m[0]);
      }, true);
      if (scan()) return;
      var obs = new MutationObserver(function(){ if (scan()) obs.disconnect(); });
      obs.observe(document.documentElement, { subtree: true, childList: true, characterData: true });
    })();
    """.trimIndent()

  fun findByText(text: String): String =
    "window.__ravenFindByText && window.__ravenFindByText(${JSONObject.quote(text)});"
}
