package com.example.ui.browser

import org.json.JSONObject

/**
 * JavaScript injected into the in-app browser. All results come back through the `RavenBridge`
 * JavaScript interface. Nothing is sent anywhere else and no page content is stored except the
 * short label/locator chosen from the copied or tapped element.
 */
object ManualBrowserScripts {
  const val BRIDGE_NAME = "RavenBridge"

  private const val HELPERS =
    """
    function __rvStable(v){ return !!v && v.length <= 64 && !/:/.test(v) && !/\d{4,}/.test(v); }
    function __rvRawText(el){ return ((el && el.textContent) || '').replace(/\s+/g, ' ').trim(); }
    function __rvVisible(el){
      if (!el || !el.getClientRects || el.getClientRects().length === 0) return false;
      var s = window.getComputedStyle(el);
      return !!s && s.visibility !== 'hidden' && s.display !== 'none' &&
        (s.opacity === '' || parseFloat(s.opacity) > 0);
    }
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
      if (lb) { var l = document.getElementById(lb); if (l) { var lt = __rvRawText(l); if (lt) return lt; } }
      var e = el;
      for (var i = 0; i < 4 && e; i++) {
        var sib = e.previousElementSibling;
        while (sib) {
          var t = __rvRawText(sib);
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
      var needle = (text || '').trim(); if (!needle || !document.body) return null;
      var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
      var best = null; var n; var seen = 0;
      while ((n = walker.nextNode()) && seen < 4000) {
        seen++;
        var t = (n.textContent || '').replace(/\s+/g, ' ').trim(); if (!t) continue;
        if (t === needle) return n.parentElement;
        if (!best && t.indexOf(needle) >= 0) best = n.parentElement;
      }
      return best;
    }
    function __rvPickBalanceTarget(el){
      if (!el || el.nodeType !== 1) return null;
      var curRe = /[${'$'}€£¥]/;
      var numRe = /[-−(]?\s*[${'$'}€£¥]?\s*[-−]?\s*\d[\d,.]*/;
      function score(node){
        if (!__rvVisible(node)) return -1;
        var t = __rvRawText(node);
        if (!t || t.length > 80 || !numRe.test(t)) return -1;
        return curRe.test(t) ? 2 : 1;
      }
      // First look at descendants (prefer deepest element holding the currency figure)
      var queue = [el]; var best = null; var bestScore = -1; var steps = 0;
      while (queue.length > 0 && steps < 120) {
        steps++;
        var node = queue.shift();
        var sc = score(node);
        if (sc >= bestScore && sc > 0) { best = node; bestScore = sc; }
        for (var i = 0; i < node.children.length && i < 20; i++) queue.push(node.children[i]);
      }
      if (best) return best;
      // Otherwise walk up to 4 parents (e.g. tapping "$" superscript inside a formatted span)
      var up = el;
      for (var k = 0; k < 4 && up && up !== document.body; k++) {
        if (score(up) > 0) return up;
        up = up.parentElement;
      }
      return el;
    }
    """

  /**
   * Arms balance capture: supports both direct tapping on the balance element AND copying text.
   * Controlled by `window.__ravenPickActive` so disarming turns it off cleanly.
   */
  val CAPTURE =
    """
    (function(){
      $HELPERS
      window.__ravenPickActive = true;
      window.__ravenFindByText = function(text){
        try {
          var el = __rvFindByText(text);
          $BRIDGE_NAME.onCopied(JSON.stringify(el ? __rvDescribe(el, text) : { copiedText: text, pageUrl: location.href, notFound: true }));
        } catch (e) {}
      };
      if (window.__ravenWandArmed) return;
      window.__ravenWandArmed = true;
      document.addEventListener('click', function(ev){
        if (!window.__ravenPickActive) return;
        try {
          var target = ev.target;
          if (!target || target.nodeType !== 1) return;
          var picked = __rvPickBalanceTarget(target) || target;
          var text = __rvRawText(picked);
          if (!text || !/\d/.test(text)) return;
          ev.preventDefault();
          ev.stopPropagation();
          var prevOutline = picked.style.outline;
          var prevOffset = picked.style.outlineOffset;
          picked.style.outline = '2px solid #6750A4';
          picked.style.outlineOffset = '3px';
          setTimeout(function(){
            try { picked.style.outline = prevOutline; picked.style.outlineOffset = prevOffset; } catch (e) {}
          }, 700);
          window.__ravenPickActive = false;
          $BRIDGE_NAME.onCopied(JSON.stringify(__rvDescribe(picked, text)));
        } catch (e) {}
      }, true);
      document.addEventListener('copy', function(){
        if (!window.__ravenPickActive) return;
        try {
          var sel = window.getSelection(); var text = sel ? sel.toString().trim() : '';
          if (!text || !sel.rangeCount) { $BRIDGE_NAME.onCopied(JSON.stringify({ copiedText: '', pageUrl: location.href })); return; }
          var c = sel.getRangeAt(0).commonAncestorContainer;
          var el = c.nodeType === 1 ? c : c.parentElement;
          window.__ravenPickActive = false;
          $BRIDGE_NAME.onCopied(JSON.stringify(__rvDescribe(el, text)));
        } catch (e) {}
      }, true);
    })();
    """.trimIndent()

  const val DISARM_CAPTURE = "window.__ravenPickActive = false;"

  /**
   * Watches for the saved balance. It checks immediately, again when DOM content changes (late
   * login, single-page apps), and on a light interval. Uses zero-reflow textContent + TreeWalker so
   * heavy banking portals stay responsive and never freeze.
   */
  fun locate(locatorJson: String): String =
    """
    (function(){
      var loc = $locatorJson;
      if (!loc || ((!loc.selectors || loc.selectors.length === 0) && !loc.labelText)) return;
      if (window.__ravenBalanceMonitor) window.__ravenBalanceMonitor.stop();
      var expectCurrency = !!(loc.valueShape && /[${'$'}€£¥]/.test(loc.valueShape));
      var amount = /[-−(]?\s*[${'$'}€£¥]?\s*[-−]?\s*\d[\d,.]*/;
      var currency = /[${'$'}€£¥]/;
      var dateOnly = /^\s*\d{1,2}[\/-]\d{1,2}[\/-]\d{2,4}\s*$/;
      var lastReport = null;
      var timer = null;
      var interval = null;
      var observer = null;
      var busy = false;
      function textOf(el){ return ((el && el.textContent) || '').replace(/\s+/g, ' ').trim(); }
      function visible(el){
        if (!el || !el.getClientRects || el.getClientRects().length === 0) return false;
        var s = window.getComputedStyle(el);
        return !!s && s.visibility !== 'hidden' && s.display !== 'none' &&
          (s.opacity === '' || parseFloat(s.opacity) > 0);
      }
      function usable(el, strictCurrency){
        if (!visible(el)) return false;
        var t = textOf(el);
        if (!t || t.length > 80 || !/\d/.test(t) || !amount.test(t)) return false;
        if (dateOnly.test(t) && !currency.test(t)) return false;
        if ((strictCurrency || expectCurrency) && !currency.test(t) && !/[.,]\d{2}\b/.test(t)) return false;
        return true;
      }
      function viaSelectors(){
        var selectors = loc.selectors || [];
        for (var i = 0; i < selectors.length; i++) {
          try {
            var els = document.querySelectorAll(selectors[i]);
            for (var j = 0; j < els.length && j < 14; j++) {
              if (usable(els[j], false)) return els[j];
            }
          } catch (e) {}
        }
        return null;
      }
      function viaLabel(){
        var label = (loc.labelText || '').trim().toLowerCase();
        if (!label || !document.body) return null;
        var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
        var n; var seen = 0;
        while ((n = walker.nextNode()) && seen < 3000) {
          seen++;
          var nt = (n.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase();
          if (nt !== label) continue;
          var el = n.parentElement;
          if (!el) continue;
          var scope = el;
          for (var up = 0; up < 3 && scope; up++) {
            scope = scope.parentElement; if (!scope) break;
            var leaves = scope.querySelectorAll('*');
            for (var j = 0; j < leaves.length && j < 40; j++) {
              var leaf = leaves[j];
              if (leaf.children.length > 0 || leaf === el || !usable(leaf, true)) continue;
              return leaf;
            }
          }
        }
        return null;
      }
      function attempt(){
        if (busy) return;
        busy = true;
        try {
          var el = viaSelectors() || viaLabel();
          if (!el) return;
          var text = textOf(el);
          if (!text || text === lastReport) return;
          lastReport = text;
          $BRIDGE_NAME.onBalanceText(text);
        } catch (e) {
        } finally {
          busy = false;
        }
      }
      function schedule(){
        if (timer) return;
        timer = setTimeout(function(){
          timer = null;
          attempt();
        }, 450);
      }
      function start(){
        attempt();
        if (document.documentElement) {
          observer = new MutationObserver(schedule);
          observer.observe(document.documentElement, {
            subtree: true,
            childList: true,
            characterData: true
          });
        }
        interval = setInterval(attempt, 2500);
      }
      window.__ravenBalanceMonitor = {
        stop: function(){
          if (timer) { clearTimeout(timer); timer = null; }
          if (interval) { clearInterval(interval); interval = null; }
          if (observer) { observer.disconnect(); observer = null; }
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
