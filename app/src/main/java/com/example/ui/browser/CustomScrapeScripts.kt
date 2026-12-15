package com.example.ui.browser

import org.json.JSONObject

/** Javascript helpers for tap-to-select setup and automatic re-extraction on custom institution pages. */
internal object CustomScrapeScripts {

  val ENABLE_PICKER =
    """
    (function(){
      var state = window.__ravenCustomPicker;
      function cssEscape(value){
        if (window.CSS && typeof window.CSS.escape === 'function') return window.CSS.escape(value);
        return String(value).replace(/([^\w-])/g, '\\$1');
      }
      function clean(s){
        return (s || '').replace(/\u00a0/g, ' ').replace(/\s+/g, ' ').trim();
      }
      function textOf(node){
        if (!node) return '';
        var raw = node.innerText || node.textContent || node.value || '';
        return clean(raw);
      }
      function findReadableElement(start){
        var cur = start;
        for (var i = 0; cur && cur.nodeType === 1 && i < 4; i++) {
          var t = textOf(cur);
          if (t.length > 0) return cur;
          cur = cur.parentElement;
        }
        return start;
      }
      function stableAttributeSelector(el, root){
        var attrs = ['data-testid', 'data-test-id', 'data-qa', 'data-cy', 'aria-label', 'name'];
        for (var i = 0; i < attrs.length; i++) {
          var attr = attrs[i];
          var val = el.getAttribute && el.getAttribute(attr);
          if (val && val.length > 0 && val.length <= 80 && !/[\r\n"]/.test(val)) {
            var candidate = '[' + attr + '="' + val.replace(/\\/g, '\\\\').replace(/"/g, '\\"') + '"]';
            try {
              if (root.querySelectorAll(candidate).length === 1) return candidate;
            } catch (e) {}
          }
        }
        return null;
      }
      function segmentInRoot(el, root){
        var parts = [];
        var cur = el;
        while (cur && cur.nodeType === 1 && cur !== root) {
          if (cur.id && cur.id.length <= 64 && !/\s/.test(cur.id)) {
            var idSel = '#' + cssEscape(cur.id);
            try {
              if (root.querySelectorAll(idSel).length === 1) {
                parts.unshift(idSel);
                return parts.join(' > ');
              }
            } catch (e) {}
          }
          var attrSel = stableAttributeSelector(cur, root);
          if (attrSel) {
            parts.unshift(attrSel);
            return parts.join(' > ');
          }
          var tag = (cur.tagName || 'div').toLowerCase();
          var parent = cur.parentNode;
          var idx = 1;
          var sameTagCount = 0;
          if (parent && parent.children) {
            for (var c = 0; c < parent.children.length; c++) {
              var sibling = parent.children[c];
              if (sibling.tagName === cur.tagName) {
                sameTagCount++;
                if (sibling === cur) idx = sameTagCount;
              }
            }
          }
          parts.unshift(sameTagCount > 1 ? (tag + ':nth-of-type(' + idx + ')') : tag);
          var joined = parts.join(' > ');
          try {
            if (root.querySelectorAll(joined).length === 1) return joined;
          } catch (e) {}
          cur = cur.parentElement;
        }
        return parts.join(' > ');
      }
      function buildDeepSelector(el){
        var segments = [];
        var cur = el;
        while (cur) {
          var rootNode = cur.getRootNode ? cur.getRootNode() : document;
          var queryRoot = rootNode === document ? document : rootNode;
          var seg = segmentInRoot(cur, queryRoot);
          if (seg) segments.unshift(seg);
          if (rootNode && rootNode.host) {
            cur = rootNode.host;
          } else {
            break;
          }
        }
        return segments.join(' >>> ');
      }
      function highlightElement(el){
        if (state.highlighted && state.highlighted.style) {
          state.highlighted.style.outline = state.priorOutline || '';
          state.highlighted.style.outlineOffset = state.priorOffset || '';
        }
        state.highlighted = el;
        state.priorOutline = el.style ? el.style.outline : '';
        state.priorOffset = el.style ? el.style.outlineOffset : '';
        if (el.style) {
          el.style.outline = '2px solid #6750A4';
          el.style.outlineOffset = '2px';
        }
      }
      if (!state) {
        state = {
          enabled: true,
          highlighted: null,
          priorOutline: '',
          priorOffset: ''
        };
        document.addEventListener('click', function(e){
          if (!window.__ravenCustomPicker || !window.__ravenCustomPicker.enabled) return;
          e.preventDefault();
          e.stopPropagation();
          if (e.stopImmediatePropagation) e.stopImmediatePropagation();
          var path = e.composedPath ? e.composedPath() : [e.target];
          var rawTarget = (path && path.length > 0 && path[0].nodeType === 1) ? path[0] : e.target;
          var target = findReadableElement(rawTarget);
          if (!target || target.nodeType !== 1) return;
          var text = textOf(target);
          if (!text) return;
          highlightElement(target);
          var selector = buildDeepSelector(target);
          if (window.RavenCustomPicker && typeof window.RavenCustomPicker.onElementPicked === 'function') {
            window.RavenCustomPicker.onElementPicked(JSON.stringify({
              pageUrl: location.href,
              selector: selector,
              text: text
            }));
          }
        }, true);
        document.addEventListener('submit', function(e){
          if (!window.__ravenCustomPicker || !window.__ravenCustomPicker.enabled) return;
          e.preventDefault();
          e.stopPropagation();
          if (e.stopImmediatePropagation) e.stopImmediatePropagation();
        }, true);
        window.__ravenCustomPicker = state;
      } else {
        state.enabled = true;
      }
      return true;
    })()
    """.trimIndent()

  val DISABLE_PICKER =
    """
    (function(){
      var state = window.__ravenCustomPicker;
      if (state) {
        state.enabled = false;
        if (state.highlighted && state.highlighted.style) {
          state.highlighted.style.outline = state.priorOutline || '';
          state.highlighted.style.outlineOffset = state.priorOffset || '';
        }
        state.highlighted = null;
      }
      return true;
    })()
    """.trimIndent()

  fun extractFields(balanceSelector: String?, dueDateSelector: String?): String {
    val quotedBalance = JSONObject.quote(balanceSelector.orEmpty())
    val quotedDueDate = JSONObject.quote(dueDateSelector.orEmpty())
    return """
    (function(balSel, dueSel){
      function clean(s){
        return (s || '').replace(/\u00a0/g, ' ').replace(/\s+/g, ' ').trim();
      }
      function queryDeep(selector){
        if (!selector) return null;
        var parts = selector.split(' >>> ');
        var root = document;
        var found = null;
        for (var i = 0; i < parts.length; i++) {
          var part = parts[i].trim();
          if (!part || !root || !root.querySelector) return null;
          found = root.querySelector(part);
          if (!found) return null;
          if (i < parts.length - 1) {
            root = found.shadowRoot;
            if (!root) return null;
          }
        }
        return found;
      }
      function readText(el){
        if (!el) return '';
        return clean(el.innerText || el.textContent || el.value || '');
      }
      var balEl = queryDeep(balSel);
      var dueEl = queryDeep(dueSel);
      return JSON.stringify({
        url: location.href,
        balanceFound: !!balEl,
        balanceText: readText(balEl),
        dueDateFound: !!dueEl,
        dueDateText: readText(dueEl)
      });
    })($quotedBalance, $quotedDueDate)
    """.trimIndent()
  }
}
