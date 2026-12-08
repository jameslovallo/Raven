package com.example.ui.browser

/** Local, user-triggered extraction from Experian's visible credit-report account section. */
internal object ExperianImportScripts {
  val INSPECT_AUTH_STATE =
    """
    (function(){
      var url = location.href;
      var text = (document.body && (document.body.innerText || document.body.textContent) || '').trim();
      var ready = text.length >= 20;
      var hasPassword = !!document.querySelector('input[type="password"]');
      var hasLoginTitle = /\b(sign\s+in\s+to\s+your\s+account|sign\s+in|log\s+in|enter\s+(?:phone|username|email)|forgot\s+username|forgot\s+password|sign\s+in\s+with\s+passkey|verification\s+code|two-factor|one-time\s+passcode)\b/i.test(text);
      var hasAuthOut = /\b(sign\s+out|log\s+out)\b/i.test(text) || !!document.querySelector('#accountsCredit');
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

      var section = document.querySelector('#accountsCredit');
      if (!section) return JSON.stringify({url:url, ok:false, message:'The report account section is not ready yet. Try again after it loads.', accounts:[]});
      function textOf(node){ return ((node && (node.innerText || node.textContent)) || '').replace(/\u00a0/g, ' ').trim(); }
      function visible(node){
        if (!node || !node.getClientRects || node.getClientRects().length === 0) return false;
        var style = window.getComputedStyle(node);
        return style && style.display !== 'none' && style.visibility !== 'hidden' && parseFloat(style.opacity || '1') > 0;
      }
      function amountFor(text){
        var balancePattern = /(?:current\s+balance|outstanding\s+balance|account\s+balance|balance|amount\s+owed|owed)/ig;
        var amountPattern = /[-−(]?\s*[${'$'}€£¥]\s*[-−]?\s*\d[\d,]*(?:\.\d{1,2})?\s*\)?/;
        var label;
        while ((label = balancePattern.exec(text)) !== null) {
          var prefix = text.slice(Math.max(0, label.index - 30), label.index);
          if (/(?:available|credit\s+limit|limit|minimum|payment\s+due|past\s+due)\s*[:\-]?\s*$/i.test(prefix)) continue;
          var remainder = text.slice(label.index + label[0].length, label.index + label[0].length + 240);
          var boundary = remainder.search(/(?:available(?:\s+credit)?|credit\s+limit|minimum\s+payment|payment\s+due|past\s+due|last\s+(?:reported|updated)|date\s+reported)/i);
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
          if (!/(?:last\s+(?:reported|updated)|date\s+(?:reported|updated)|reported\s+on|updated\s+on|as\s+of)/i.test(lines[i])) continue;
          var match = lines[i].match(datePattern);
          if (match) return match[1];
          if (i + 1 < lines.length) {
            match = lines[i + 1].match(datePattern);
            if (match) return match[1];
          }
        }
        return '';
      }
      function categoryFor(text){
        if (/credit\s+card|charge\s+card/i.test(text)) return 'CREDIT_CARDS';
        if (/mortgage|\bloan\b|auto\s+finance|student\s+loan/i.test(text)) return 'LOANS_MORTGAGE';
        if (/checking/i.test(text)) return 'CHECKING';
        if (/saving/i.test(text)) return 'SAVINGS';
        if (/retirement|401\s*\(?k\)?|\bira\b/i.test(text)) return 'RETIREMENT';
        return 'CREDIT_CARDS';
      }

      var headings = Array.prototype.filter.call(section.querySelectorAll('.list-row-heading'), visible);
      var accounts = [];
      headings.forEach(function(heading){
        var institution = textOf(heading).split(/[\r\n]+/)[0].trim();
        if (!institution) return;
        var node = heading.parentElement;
        var rowText = '';
        for (var depth = 0; node && node !== section && depth < 8; depth++, node = node.parentElement) {
          var headingCount = node.querySelectorAll('.list-row-heading').length +
            (node.classList && node.classList.contains('list-row-heading') ? 1 : 0);
          if (headingCount > 1) break;
          var candidate = textOf(node);
          if (candidate.length > 1800) break;
          if (amountFor(candidate)) { rowText = candidate; break; }
        }
        if (!rowText) return;
        accounts.push({
          institution: institution,
          balanceText: amountFor(rowText),
          reportedDateText: dateFor(rowText),
          category: categoryFor(rowText)
        });
      });
      return JSON.stringify({url:url, ok:true, accounts:accounts});
    })()
    """.trimIndent()
}