/*
 * One step of a store claim. The app injects this file and calls claimStep() about once a second
 * until it returns a final state. It is a plain page script so it can be tested in a browser.
 *
 * Epic flow, recorded from a real claim on 2026-12-26:
 *   "Get" on the product page -> same-origin <iframe src="/checkout"> -> "Add to library" in it
 *   -> the product page button becomes "In Library".
 *
 * Returns "STATE" or "STATE:detail".
 *   OWNED                                  final: the store shows the game in the library
 *   LOGIN, CAPTCHA, PAID, UNAVAILABLE      final: a person has to look
 *   CLICKED, WAITING                       call again
 *
 * It presses only the exact labels below. It never presses "Place order" or "Buy now", never solves
 * a captcha, and presses "Add to library" only when the checkout shows a zero total and nothing else.
 */
(function () {
  var RETRY_MS = 20000;
  var MAX_CLICKS = 3;
  var memory = window.__claimMemory = window.__claimMemory || { clicks: {}, last: {} };

  function label(node) {
    return (node.innerText || node.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim().toLowerCase();
  }
  function buttons(doc) {
    return Array.prototype.slice.call(doc.querySelectorAll('button, [role="button"]'));
  }
  function find(doc, wanted) {
    return buttons(doc).filter(function (b) { return wanted.indexOf(label(b)) >= 0; })[0] || null;
  }
  function enabled(button) {
    return !button.disabled && button.getAttribute('aria-disabled') !== 'true';
  }
  function press(name, button) {
    if (!enabled(button)) return 'WAITING:' + name + ' is not ready';
    var now = Date.now();
    if (memory.last[name] && now - memory.last[name] < RETRY_MS) return 'WAITING:after ' + name;
    if ((memory.clicks[name] || 0) >= MAX_CLICKS) return 'UNAVAILABLE:' + name + ' had no effect';
    memory.clicks[name] = (memory.clicks[name] || 0) + 1;
    memory.last[name] = now;
    button.click();
    return 'CLICKED:' + name;
  }

  /* hCaptcha loads an invisible frame on every Epic claim and can take a minute to pass. Only a visible puzzle needs a person. */
  function captchaShowing() {
    var frames = document.querySelectorAll('iframe[src*="hcaptcha.com"], iframe[src*="arkoselabs.com"], iframe[src*="recaptcha"]');
    return Array.prototype.some.call(frames, function (frame) {
      var box = frame.getBoundingClientRect();
      if (box.width < 200 || box.height < 200) return false;
      if (box.bottom <= 0 || box.right <= 0 || box.top >= innerHeight || box.left >= innerWidth) return false;
      for (var e = frame; e && e !== document.documentElement; e = e.parentElement) {
        var style = getComputedStyle(e);
        if (style.visibility === 'hidden' || style.display === 'none' || Number(style.opacity) === 0) return false;
      }
      return true;
    });
  }

  /* 'none' until the total has loaded, then 'zero' or 'paid'. */
  function total(text) {
    var amounts = text.match(/(?:[$€£¥₹]|\b(?:USD|EUR|GBP|CAD|AUD)\b)\s*\d[\d.,]*|\d[\d.,]*\s*(?:[€£¥₹]|\b(?:USD|EUR|GBP|CAD|AUD)\b)/gi) || [];
    if (!amounts.length) return 'none';
    return amounts.some(function (amount) { return /[1-9]/.test(amount); }) ? 'paid' : 'zero';
  }

  function checkoutDocument() {
    if (/^\/(?:[a-z-]+\/)?checkout/i.test(location.pathname)) return document;
    var frames = document.querySelectorAll('iframe[src*="/checkout"], iframe[src*="/purchase"]');
    for (var i = 0; i < frames.length; i++) {
      try {
        var doc = frames[i].contentDocument;
        if (doc && doc.body) return doc;
      } catch (e) { /* another origin; not Epic's recorded checkout */ }
    }
    return null;
  }

  function epic(options) {
    if (/\/id\/login/.test(location.pathname)) return 'LOGIN';
    if (location.hostname !== 'store.epicgames.com') return 'WAITING:' + location.hostname;

    var checkout = checkoutDocument();
    if (checkout) {
      /* "Add to library" also confirms the account holder is over 18 and accepts the game's EULA. */
      if (!options.epicAutoAccept) return 'WAITING:tap Add to library yourself';
      var add = find(checkout, ['add to library']);
      var price = total(checkout.body.innerText || '');
      if (price === 'paid') return 'PAID:checkout shows a price';
      if (add) return price === 'zero' ? press('add to library', add) : 'WAITING:checkout total';
      if (find(checkout, ['place order', 'buy now', 'pay now'])) return 'PAID:checkout asks for an order';
      return 'WAITING:checkout';
    }

    /* The game's own button comes before the add-on cards further down the page. */
    var main = find(document, ['get', 'in library', 'owned', 'buy now', 'pre-purchase', 'unavailable', 'coming soon']);
    var text = main ? label(main) : '';
    if (text === 'in library' || text === 'owned') return 'OWNED';
    var nav = document.querySelector('egs-navigation');
    if (nav && nav.getAttribute('isloggedin') === 'false') return 'LOGIN';
    if (text === 'get') return options.epicAutoAccept ? press('get', main) : 'WAITING:tap Get yourself';
    if (text === 'buy now' || text === 'pre-purchase') return 'PAID:the game is not free now';
    if (text) return 'UNAVAILABLE:' + text;
    return 'WAITING:no claim button yet';
  }

  function gog(options) {
    if (location.pathname === '/giveaway/thank-you') return 'OWNED';
    var button = document.querySelector('[selenium-id="giveawayButton"]');
    if (!button) return 'WAITING:no giveaway button';
    if (!options.gogAutoAccept) return 'WAITING:tap Add to library yourself';
    return press('add to library', button);
  }

  window.claimStep = function (store, options) {
    if (captchaShowing()) return 'CAPTCHA';
    if (store === 'epic') return epic(options || {});
    if (store === 'gog') return gog(options || {});
    return 'WAITING:manual store';
  };
})();
