package com.example.ui.browser

/** Local, user-triggered extraction from Experian's visible credit-report account sections. */
internal object ExperianImportScripts {
  val INSPECT_AUTH_STATE =
    """
    (function(){
      var url = location.href;
      var text = (document.body && (document.body.innerText || document.body.textContent) || '').trim();
      var ready = text.length >= 20;
      var hasPassword = !!document.querySelector('input[type="password"]');
      var hasLoginTitle = /\b(sign\s+in\s+to\s+your\s+account|sign\s+in|log\s+in|enter\s+(?:phone|username|email)|forgot\s+username|forgot\s+password|sign\s+in\s+with\s+passkey|verification\s+code|two-factor|one-time\s+passcode)\b/i.test(text);
      var hasReportSection = !!document.querySelector('#accountsCredit, #accountsAutoLoans, #accountsRealEstateLoans, #accountsStudentLoans, app-accounts');
      var hasAuthOut = /\b(sign\s+out|log\s+out)\b/i.test(text) || hasReportSection;
      return JSON.stringify({
        url: url,
        ready: ready,
        isAuthUi: hasPassword || (hasLoginTitle && !hasAuthOut),
        hasAuthenticatedUi: hasAuthOut
      });
    })()
    """.trimIndent()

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