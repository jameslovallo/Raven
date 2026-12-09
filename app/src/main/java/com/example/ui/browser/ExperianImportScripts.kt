package com.example.ui.browser

/** Local, user-triggered extraction from Experian's visible credit-report account sections. */
internal object ExperianImportScripts {
  val INSPECT_AUTH_STATE =
    """
    (function(){
      var url = location.href;
      function clean(s){ return (s || '').replace(/\s+/g, ' ').trim(); }
      function visible(node){
        if (!node || node.nodeType !== 1) return false;
        if (node.getClientRects && node.getClientRects().length === 0) return false;
        var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
        return !style || (style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity || '1') > 0);
      }
      function walkDeep(root, visitor, depth){
        if (!root || (depth || 0) > 40) return;
        visitor(root);
        if (root.shadowRoot) walkDeep(root.shadowRoot, visitor, (depth || 0) + 1);
        if (root.tagName && root.tagName.toUpperCase() === 'IFRAME') {
          try {
            if (root.contentDocument) walkDeep(root.contentDocument, visitor, (depth || 0) + 1);
          } catch (e) {}
        }
        var kids = root.children || root.childNodes;
        if (!kids) return;
        for (var i = 0; i < kids.length; i++) {
          if (kids[i] && kids[i].nodeType === 1) walkDeep(kids[i], visitor, (depth || 0) + 1);
        }
      }
      function labelMetaFor(el){
        var parts = [
          el.getAttribute('autocomplete'),
          el.getAttribute('inputmode'),
          el.getAttribute('pattern'),
          el.name,
          el.id,
          el.placeholder,
          el.getAttribute('aria-label'),
          el.getAttribute('data-testid'),
          el.getAttribute('data-ecs-tt')
        ];
        if (el.labels) {
          for (var l = 0; l < el.labels.length; l++) parts.push(el.labels[l].innerText || el.labels[l].textContent);
        }
        var wrappedLabel = el.closest ? el.closest('label') : null;
        if (wrappedLabel) parts.push(wrappedLabel.innerText || wrappedLabel.textContent);
        var host = el.getRootNode && el.getRootNode().host;
        if (host && host.getAttribute) {
          parts.push(host.getAttribute('label'), host.getAttribute('name'), host.getAttribute('aria-label'), host.getAttribute('placeholder'), host.id);
        }
        return clean(parts.join(' ')).toLowerCase();
      }
      var inputs = [];
      var textChunks = [];
      var hasReportSection = false;
      walkDeep(document, function(el){
        if (!el) return;
        if (el.nodeType === 9 && el.body) {
          var bodyTxt = clean(el.body.innerText || el.body.textContent || '');
          if (bodyTxt) textChunks.push(bodyTxt);
          return;
        }
        if (el.nodeType !== 1) return;
        if (el.matches && el.matches('#accountsCredit, #accountsAutoLoans, #accountsRealEstateLoans, #accountsStudentLoans, app-accounts, atlas-credit-list-row, [data-ecs-tt^="ecs-tt-report-ex-account-"]')) {
          hasReportSection = true;
        }
        if (el.tagName && el.tagName.toUpperCase() === 'INPUT' && visible(el) && !el.disabled && !el.readOnly) {
          inputs.push(el);
        }
      }, 0);
      var text = clean(textChunks.join(' '));
      var ready = text.length >= 20 || inputs.length > 0;
      var hasPassword = inputs.some(function(el){ return (el.type || '').toLowerCase() === 'password'; });
      var singleCharCount = 0;
      var hasOtpInput = false;
      var hasEmptyPhoneInput = false;
      inputs.forEach(function(el){
        var type = (el.type || 'text').toLowerCase();
        if (type === 'hidden' || type === 'submit' || type === 'button' || type === 'checkbox' || type === 'radio') return;
        var maxLenAttr = parseInt(el.getAttribute('maxlength') || '0', 10);
        var sizeAttr = parseInt(el.getAttribute('size') || '0', 10);
        if (maxLenAttr === 1 || el.maxLength === 1 || sizeAttr === 1) singleCharCount++;
        var meta = labelMetaFor(el);
        if (!/(postal|zip|country|promo|coupon|referral)/i.test(meta) && /(one-time-code|otp|verification|confirmation|confirm|passcode|code|pin|challenge|token|digit)/i.test(meta)) {
          hasOtpInput = true;
        } else if (type !== 'password' && !(el.value || '').trim() && /(phone|username|email|tel|mobile|user|account)/i.test(meta)) {
          hasEmptyPhoneInput = true;
        }
      });
      if (singleCharCount >= 4) hasOtpInput = true;
      var hasOtpText = /\b(confirmation\s+code|verification\s+code|security\s+code|sms\s+code|\d+[- ]digit\s+code|enter\s+(?:the\s+|your\s+)?(?:\d+[- ]digit\s+)?(?:confirmation|verification|security|one[- ]time)?\s*code|two-factor|one-time\s+passcode|sent\s+(?:you\s+)?(?:a\s+)?code|verify\s+your\s+identity|confirm\s+your\s+identity)\b/i.test(text);
      var hasLoginTitle = /\b(sign\s+in\s+to\s+your\s+account|sign\s+in|log\s+in|enter\s+(?:phone|username|email)|forgot\s+username|forgot\s+password|sign\s+in\s+with\s+passkey|confirmation\s+code|verification\s+code|two-factor|one-time\s+passcode)\b/i.test(text);
      var hasAuthOut = /\b(sign\s+out|log\s+out|balance\s+updated|closed\s+accounts)\b/i.test(text) || hasReportSection;
      var needsOtp = !hasAuthOut && (hasOtpInput || hasOtpText);
      var needsPhoneField = !hasAuthOut && !hasPassword && !needsOtp && hasEmptyPhoneInput;
      return JSON.stringify({
        url: url,
        ready: ready,
        isAuthUi: hasPassword || needsOtp || (hasLoginTitle && !hasAuthOut),
        hasAuthenticatedUi: hasAuthOut,
        needsPhoneField: needsPhoneField,
        needsOtp: needsOtp
      });
    })()
    """.trimIndent()

  fun fillLoginIdentifier(identifier: String): String {
    val quoted = org.json.JSONObject.quote(identifier)
    return """
    (function(val){
      function visible(node){
        if (!node || node.nodeType !== 1) return false;
        if (node.getClientRects && node.getClientRects().length === 0) return false;
        var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
        return !style || (style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity || '1') > 0);
      }
      function walkDeep(root, visitor, depth){
        if (!root || (depth || 0) > 40) return;
        visitor(root);
        if (root.shadowRoot) walkDeep(root.shadowRoot, visitor, (depth || 0) + 1);
        if (root.tagName && root.tagName.toUpperCase() === 'IFRAME') {
          try {
            if (root.contentDocument) walkDeep(root.contentDocument, visitor, (depth || 0) + 1);
          } catch (e) {}
        }
        var kids = root.children || root.childNodes;
        if (!kids) return;
        for (var i = 0; i < kids.length; i++) {
          if (kids[i] && kids[i].nodeType === 1) walkDeep(kids[i], visitor, (depth || 0) + 1);
        }
      }
      function setNativeValue(input, nextVal){
        try { input.focus(); } catch (e) {}
        var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
        var desc = proto && Object.getOwnPropertyDescriptor(proto, 'value');
        if (desc && desc.set) desc.set.call(input, nextVal);
        else input.value = nextVal;
        try {
          input.dispatchEvent(new InputEvent('input', { data: nextVal, inputType: 'insertText', bubbles: true, composed: true }));
        } catch (e) {
          input.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
        }
        input.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
      }
      var inputs = [];
      walkDeep(document, function(el){
        if (el && el.nodeType === 1 && el.tagName && el.tagName.toUpperCase() === 'INPUT' && visible(el) && !el.disabled && !el.readOnly) {
          inputs.push(el);
        }
      }, 0);
      var target = null;
      for (var i = 0; i < inputs.length; i++) {
        var el = inputs[i];
        var type = (el.type || 'text').toLowerCase();
        if (type === 'password' || type === 'hidden' || type === 'submit' || type === 'button' || type === 'checkbox' || type === 'radio' || type === 'search') continue;
        var meta = [el.getAttribute('autocomplete'), el.name, el.id, el.placeholder, el.getAttribute('aria-label')].join(' ').toLowerCase();
        if (/(one-time-code|otp|verification|confirmation|passcode)/i.test(meta)) continue;
        if (/(phone|username|email|tel|mobile)/i.test(meta) || type === 'tel' || type === 'email') {
          target = el;
          break;
        }
        if (!target && (type === 'text' || !el.type)) target = el;
      }
      if (!target) return false;
      if ((target.value || '').trim().length > 0) return false;
      setNativeValue(target, val);
      return true;
    })($quoted)
    """.trimIndent()
  }

  fun fillVerificationCode(code: String): String {
    val quoted = org.json.JSONObject.quote(code)
    return """
    (function(raw){
      var digits = (raw || '').replace(/\D/g, '');
      if (!digits) return false;
      function clean(s){ return (s || '').replace(/\s+/g, ' ').trim(); }
      function visible(node){
        if (!node || node.nodeType !== 1) return false;
        if (node.getClientRects && node.getClientRects().length === 0) return false;
        var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
        return !style || (style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity || '1') > 0);
      }
      function walkDeep(root, visitor, depth){
        if (!root || (depth || 0) > 40) return;
        visitor(root);
        if (root.shadowRoot) walkDeep(root.shadowRoot, visitor, (depth || 0) + 1);
        if (root.tagName && root.tagName.toUpperCase() === 'IFRAME') {
          try {
            if (root.contentDocument) walkDeep(root.contentDocument, visitor, (depth || 0) + 1);
          } catch (e) {}
        }
        var kids = root.children || root.childNodes;
        if (!kids) return;
        for (var i = 0; i < kids.length; i++) {
          if (kids[i] && kids[i].nodeType === 1) walkDeep(kids[i], visitor, (depth || 0) + 1);
        }
      }
      function labelMetaFor(el){
        var parts = [
          el.getAttribute('autocomplete'),
          el.getAttribute('inputmode'),
          el.getAttribute('pattern'),
          el.name,
          el.id,
          el.placeholder,
          el.getAttribute('aria-label'),
          el.getAttribute('data-testid'),
          el.getAttribute('data-ecs-tt')
        ];
        if (el.labels) {
          for (var l = 0; l < el.labels.length; l++) parts.push(el.labels[l].innerText || el.labels[l].textContent);
        }
        var wrappedLabel = el.closest ? el.closest('label') : null;
        if (wrappedLabel) parts.push(wrappedLabel.innerText || wrappedLabel.textContent);
        var host = el.getRootNode && el.getRootNode().host;
        if (host && host.getAttribute) {
          parts.push(host.getAttribute('label'), host.getAttribute('name'), host.getAttribute('aria-label'), host.getAttribute('placeholder'), host.id);
        }
        return clean(parts.join(' ')).toLowerCase();
      }
      function setNativeValue(input, nextVal){
        try { input.focus(); } catch (e) {}
        input.dispatchEvent(new KeyboardEvent('keydown', { key: nextVal.slice(-1) || '', bubbles: true, composed: true }));
        var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
        var desc = proto && Object.getOwnPropertyDescriptor(proto, 'value');
        if (desc && desc.set) desc.set.call(input, nextVal);
        else input.value = nextVal;
        try {
          input.dispatchEvent(new InputEvent('input', { data: nextVal, inputType: 'insertText', bubbles: true, composed: true }));
        } catch (e) {
          input.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
        }
        input.dispatchEvent(new Event('change', { bubbles: true, composed: true }));
        input.dispatchEvent(new KeyboardEvent('keyup', { key: nextVal.slice(-1) || '', bubbles: true, composed: true }));
      }
      var inputs = [];
      walkDeep(document, function(el){
        if (el && el.nodeType === 1 && el.tagName && el.tagName.toUpperCase() === 'INPUT' && visible(el) && !el.disabled && !el.readOnly) {
          var type = (el.type || 'text').toLowerCase();
          if (type !== 'hidden' && type !== 'submit' && type !== 'button' && type !== 'checkbox' && type !== 'radio' && type !== 'password' && type !== 'search') {
            inputs.push(el);
          }
        }
      }, 0);
      var singleBoxes = inputs.filter(function(el){
        var maxLenAttr = parseInt(el.getAttribute('maxlength') || '0', 10);
        var sizeAttr = parseInt(el.getAttribute('size') || '0', 10);
        return maxLenAttr === 1 || el.maxLength === 1 || sizeAttr === 1;
      });
      if (singleBoxes.length < digits.length && inputs.length === digits.length) {
        var allDigitLike = inputs.every(function(el){
          var meta = labelMetaFor(el);
          var t = (el.type || 'text').toLowerCase();
          return /(digit|otp|code|pin|confirmation|verification|numeric)/.test(meta) || t === 'tel' || t === 'number';
        });
        if (allDigitLike) singleBoxes = inputs;
      }
      if (singleBoxes.length >= digits.length) {
        for (var i = 0; i < digits.length; i++) {
          setNativeValue(singleBoxes[i], digits.charAt(i));
        }
        return true;
      }
      var target = null;
      for (var j = 0; j < inputs.length; j++) {
        var el = inputs[j];
        var meta = labelMetaFor(el);
        if (!/(postal|zip|country|promo|coupon|referral)/i.test(meta) &&
            (/(one-time-code|otp|verification|confirmation|confirm|passcode|code|pin|challenge|token|digit|numeric)/i.test(meta) || el.type === 'tel' || el.type === 'number')) {
          target = el;
          break;
        }
      }
      if (!target) {
        var emptyInputs = inputs.filter(function(el){ return !(el.value || '').trim(); });
        if (emptyInputs.length === 1) target = emptyInputs[0];
        else if (inputs.length === 1) target = inputs[0];
      }
      if (!target) return false;
      setNativeValue(target, digits);
      return true;
    })($quoted)
    """.trimIndent()
  }

  val SCAN_REPORT =
    """
    (function(){
      var url = location.href;
      var onReport = location.protocol === 'https:' &&
        location.hostname.toLowerCase() === 'usa.experian.com' &&
        /^\/mfe\/credit\/report\/experian\/now\/?$/i.test(location.pathname);
      if (!onReport) return JSON.stringify({url:url, ok:false, message:'Open your Experian credit report before scanning.', accounts:[]});

      function clean(s){ return (s || '').replace(/\u00a0/g, ' ').replace(/\s+/g, ' ').trim(); }
      function textOf(node){ return ((node && (node.innerText || node.textContent)) || '').replace(/\u00a0/g, ' ').trim(); }
      function visible(node){
        if (!node || node.nodeType !== 1) return false;
        if (node.getClientRects && node.getClientRects().length === 0) return false;
        var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
        return !style || (style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity || '1') > 0);
      }

      function walkDeep(root, visitor, depth){
        if (!root || (depth || 0) > 40) return;
        visitor(root);
        if (root.shadowRoot) walkDeep(root.shadowRoot, visitor, (depth || 0) + 1);
        if (root.tagName && root.tagName.toUpperCase() === 'IFRAME') {
          try {
            if (root.contentDocument) walkDeep(root.contentDocument, visitor, (depth || 0) + 1);
          } catch (e) {}
        }
        var kids = root.children || root.childNodes;
        if (!kids) return;
        for (var i = 0; i < kids.length; i++) {
          if (kids[i] && kids[i].nodeType === 1) walkDeep(kids[i], visitor, (depth || 0) + 1);
        }
      }

      function queryDeepAll(root, matcher){
        var results = [];
        walkDeep(root, function(el){
          if (el.nodeType === 1 && matcher(el)) results.push(el);
        }, 0);
        return results;
      }

      function deepTextOf(root){
        var parts = [];
        function collect(node, depth){
          if (!node || depth > 40) return;
          if (node.nodeType === 3) {
            var t = clean(node.nodeValue);
            if (t) parts.push(t);
            return;
          }
          if (node.nodeType === 1) {
            var style = window.getComputedStyle ? window.getComputedStyle(node) : null;
            if (style && (style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') === 0)) return;
            if (node.shadowRoot) collect(node.shadowRoot, depth + 1);
          }
          var kids = node.childNodes;
          if (!kids) return;
          for (var i = 0; i < kids.length; i++) collect(kids[i], depth + 1);
        }
        collect(root, 0);
        return parts.join('\n');
      }

      function amountFor(text){
        var balancePattern = /(?:current\s+balance|outstanding\s+balance|account\s+balance|balance|amount\s+owed|owed)/ig;
        var amountPattern = /[-−(]?\s*[${'$'}€£¥]\s*[-−]?\s*\d[\d,]*(?:\.\d{1,2})?\s*\)?/;
        var label;
        while ((label = balancePattern.exec(text)) !== null) {
          var prefix = text.slice(Math.max(0, label.index - 30), label.index);
          if (/(?:available|credit\s+limit|limit|minimum|payment\s+due|past\s+due|total\s+)\s*[:\-]?\s*$/i.test(prefix)) continue;
          var remainder = text.slice(label.index + label[0].length, label.index + label[0].length + 240);
          var boundary = remainder.search(/(?:available(?:\s+credit)?|credit\s+limit|minimum\s+payment|payment\s+due|past\s+due|last\s+(?:reported|updated)|date\s+reported|balance\s+updated)/i);
          var segment = boundary < 0 ? remainder : remainder.slice(0, boundary);
          var match = segment.match(amountPattern);
          if (match) return match[0].trim();
        }
        return '';
      }

      function dateFor(text){
        var lines = text.split(/[\r\n]+/).map(function(line){ return line.trim(); }).filter(Boolean);
        var datePattern = /\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2}(?:,\s*|\s+)\d{4})\b/i;
        for (var i = 0; i < lines.length; i++) {
          if (!/(?:balance\s+updated|last\s+(?:reported|updated)|date\s+(?:reported|updated)|reported\s+on|updated\s+on|as\s+of)/i.test(lines[i])) continue;
          var match = lines[i].match(datePattern);
          if (match) return match[1];
          if (i + 1 < lines.length) {
            match = lines[i + 1].match(datePattern);
            if (match) return match[1];
          }
        }
        return '';
      }

      function sectionMetaFor(node){
        var cur = node;
        var hints = [];
        while (cur && cur.nodeType === 1) {
          var id = cur.id || '';
          var tt = cur.getAttribute ? (cur.getAttribute('data-ecs-tt') || '') : '';
          var tms = cur.getAttribute ? (cur.getAttribute('data-ecs-tms') || '') : '';
          hints.push(id + ' ' + tt + ' ' + tms);
          if (id === 'accountsCredit' || /account-credit|cc-open/i.test(tt + ' ' + tms)) {
            return { kind: 'credit_card', category: 'CREDIT_CARDS', fallbackName: 'Credit Card Account' };
          }
          if (id === 'accountsAutoLoans' || /account-auto|auto-open/i.test(tt + ' ' + tms)) {
            return { kind: 'auto_loan', category: 'LOANS_MORTGAGE', fallbackName: 'Auto Loan Account' };
          }
          if (id === 'accountsRealEstateLoans' || /account-real-estate|re-open/i.test(tt + ' ' + tms)) {
            return { kind: 'real_estate', category: 'LOANS_MORTGAGE', fallbackName: 'Mortgage Account' };
          }
          if (id === 'accountsStudentLoans' || /account-student|student-open/i.test(tt + ' ' + tms)) {
            return { kind: 'student_loan', category: 'LOANS_MORTGAGE', fallbackName: 'Student Loan Account' };
          }
          cur = cur.parentElement;
        }
        var combined = hints.join(' ');
        if (/auto/i.test(combined)) return { kind: 'auto_loan', category: 'LOANS_MORTGAGE', fallbackName: 'Auto Loan Account' };
        if (/real.?estate|mortgage/i.test(combined)) return { kind: 'real_estate', category: 'LOANS_MORTGAGE', fallbackName: 'Mortgage Account' };
        if (/student/i.test(combined)) return { kind: 'student_loan', category: 'LOANS_MORTGAGE', fallbackName: 'Student Loan Account' };
        return { kind: 'credit_card', category: 'CREDIT_CARDS', fallbackName: 'Credit Account' };
      }

      function isIgnoredTitle(t){
        if (!t) return true;
        if (/^(?:balance|balance\s+updated|link\s+card\s+name|what'?s\s+this\??|explore\s+credit\s+cards?|chevron|credit\s+limit|available\s+credit|payment\s+status|account\s+status|\|)$/i.test(t)) return true;
        if (/^[${'$'}€£¥\d,.()\s+-]+$/.test(t)) return true;
        if (/^(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2},?\s+\d{4}$/i.test(t)) return true;
        return false;
      }

      function headingForAtlasRow(row){
        var searchRoots = row.shadowRoot ? [row.shadowRoot, row] : [row];
        var selectors = [
          '.list-row-heading',
          '[part*="heading"]',
          '[part*="title"]',
          '[class*="heading"]',
          '[class*="title"]',
          '[role="heading"]',
          'h1, h2, h3, h4, h5, h6',
          '[slot="heading"]',
          '[slot="title"]'
        ];
        for (var r = 0; r < searchRoots.length; r++) {
          var root = searchRoots[r];
          for (var s = 0; s < selectors.length; s++) {
            var matches = queryDeepAll(root, function(el){ return el.matches && el.matches(selectors[s]); });
            for (var m = 0; m < matches.length; m++) {
              var cand = clean(deepTextOf(matches[m]).split(/[\r\n]+/)[0]);
              if (!isIgnoredTitle(cand)) return cand;
            }
          }
        }
        var propKeys = ['heading', 'title', 'label', 'primaryText', 'headerText'];
        for (var p = 0; p < propKeys.length; p++) {
          var propVal = row[propKeys[p]];
          if (typeof propVal === 'string') {
            var c = clean(propVal);
            if (!isIgnoredTitle(c)) return c;
          }
        }
        var attrKeys = ['heading', 'title', 'label', 'primary-text', 'aria-label'];
        for (var a = 0; a < attrKeys.length; a++) {
          var attrVal = row.getAttribute ? row.getAttribute(attrKeys[a]) : '';
          if (attrVal) {
            var ca = clean(attrVal);
            if (!isIgnoredTitle(ca)) return ca;
          }
        }
        var linkEl = row.querySelector ? row.querySelector('[data-ecs-tms^="cr-accounts-link-"]') : null;
        if (linkEl) {
          var tmsLink = clean((linkEl.getAttribute('data-ecs-tms') || '').replace(/^cr-accounts-link-/i, ''));
          if (!isIgnoredTitle(tmsLink)) return tmsLink;
        }
        if (row.shadowRoot) {
          var shadowLines = deepTextOf(row.shadowRoot).split(/[\r\n]+/).map(clean).filter(function(l){ return !isIgnoredTitle(l); });
          if (shadowLines.length > 0) return shadowLines[0];
        }
        return '';
      }

      var sectionRoots = queryDeepAll(document, function(el){
        if (el.matches && el.matches('#accountsCredit, #accountsAutoLoans, #accountsRealEstateLoans, #accountsStudentLoans, [data-ecs-tt^="ecs-tt-report-ex-account-"]')) {
          return true;
        }
        return el.tagName && el.tagName.toUpperCase() === 'APP-ACCOUNTS' && !el.closest('#accountsCredit, #accountsAutoLoans, #accountsRealEstateLoans, #accountsStudentLoans, [data-ecs-tt^="ecs-tt-report-ex-account-"]');
      });

      var atlasRows = [];
      var seenRows = [];
      sectionRoots.forEach(function(sec){
        var foundRows = queryDeepAll(sec, function(el){
          return el.tagName && el.tagName.toUpperCase() === 'ATLAS-CREDIT-LIST-ROW';
        });
        foundRows.forEach(function(row){
          if (seenRows.indexOf(row) === -1) {
            seenRows.push(row);
            atlasRows.push(row);
          }
        });
      });

      if (sectionRoots.length === 0 && atlasRows.length === 0) {
        var anyLegacyHeading = queryDeepAll(document, function(el){
          return el.classList && el.classList.contains('list-row-heading') && visible(el);
        });
        if (anyLegacyHeading.length === 0) {
          return JSON.stringify({url:url, ok:false, message:'The report account section is not ready yet. Try again after it loads.', accounts:[]});
        }
      }

      var accounts = [];
      atlasRows.forEach(function(row){
        if (row.closest && (row.closest('app-self-reported-accounts') || row.closest('.ecs-next-card__expand-container'))) return;
        if (row.classList && row.classList.contains('credit-cards-perks-desktop')) return;
        var tms = row.getAttribute ? (row.getAttribute('data-ecs-tms') || '') : '';
        if (/closed/i.test(tms)) return;
        if (!visible(row)) return;

        var rowText = deepTextOf(row);
        var balance = amountFor(rowText);
        if (!balance) return;

        var meta = sectionMetaFor(row);
        var institution = headingForAtlasRow(row) || meta.fallbackName;
        var category = meta.category;
        if (/checking/i.test(institution) && !/credit/i.test(institution)) category = 'CHECKING';
        else if (/saving/i.test(institution) && !/credit/i.test(institution)) category = 'SAVINGS';
        else if (/retirement|401\s*\(?k\)?|\bira\b/i.test(institution)) category = 'RETIREMENT';

        accounts.push({
          institution: institution,
          balanceText: balance,
          reportedDateText: dateFor(rowText),
          category: category,
          sectionKind: meta.kind,
          tmsTag: tms
        });
      });

      if (accounts.length === 0) {
        var fallbackHeadings = queryDeepAll(document, function(el){
          return el.classList && el.classList.contains('list-row-heading') && visible(el);
        });
        fallbackHeadings.forEach(function(heading){
          var institution = clean(textOf(heading).split(/[\r\n]+/)[0]);
          if (isIgnoredTitle(institution)) return;
          var meta = sectionMetaFor(heading);
          var node = heading.parentElement;
          var rowText = '';
          for (var depth = 0; node && depth < 8; depth++, node = node.parentElement) {
            var candidate = textOf(node);
            if (candidate.length > 1800) break;
            if (amountFor(candidate)) { rowText = candidate; break; }
          }
          if (!rowText) return;
          accounts.push({
            institution: institution,
            balanceText: amountFor(rowText),
            reportedDateText: dateFor(rowText),
            category: meta.category,
            sectionKind: meta.kind,
            tmsTag: ''
          });
        });
      }

      return JSON.stringify({url:url, ok:true, accounts:accounts});
    })()
    """.trimIndent()
}