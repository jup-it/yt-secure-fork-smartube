if (!Object.hasOwn) {
  Object.hasOwn = function (obj, key) {
    if (obj == null) {
      throw new TypeError("Object.hasOwn called on null or undefined");
    }
    return Object.prototype.hasOwnProperty.call(obj, key);
  };
}

if (typeof URL === 'undefined') {
  globalThis.URL = function (url) {
    this.href = String(url);
    this.protocol = '';
    this.hostname = '';
    this.port = '';
    this.pathname = '/';
    this.search = '';
    this.hash = '';

    // The standalone solver needs absolute HTTP(S) URLs only. Parse delimiters in linear time.
    const value = this.href;
    const separator = value.indexOf('://');
    const protocol = value.slice(0, separator);
    if (separator < 0 || (protocol !== 'http' && protocol !== 'https')) return;

    let authorityEnd = value.length;
    for (const delimiter of ['/', '?', '#']) {
      const index = value.indexOf(delimiter, separator + 3);
      if (index >= 0 && index < authorityEnd) authorityEnd = index;
    }
    const authority = value.slice(separator + 3, authorityEnd);
    const colon = authority.indexOf(':');
    const hostname = colon < 0 ? authority : authority.slice(0, colon);
    const port = colon < 0 ? '' : authority.slice(colon + 1);
    // The original standalone polyfill supports hostnames and numeric ports.
    if (!hostname || (colon >= 0 && !/^[0-9]+$/.test(port))) return;

    const hashStart = value.indexOf('#', authorityEnd);
    const end = hashStart < 0 ? value.length : hashStart;
    const queryStart = value.indexOf('?', authorityEnd);
    const hasQuery = queryStart >= 0 && queryStart < end;
    this.protocol = protocol + ':';
    this.hostname = hostname;
    this.port = port;
    this.pathname = value.slice(authorityEnd, hasQuery ? queryStart : end) || '/';
    if (hasQuery) this.search = value.slice(queryStart, end);
    if (hashStart >= 0) this.hash = value.slice(hashStart);
  };
}

if (typeof window === 'undefined') {
  globalThis.window = globalThis;
}

if (typeof self === 'undefined') {
  globalThis.self = globalThis;
}

if (!window.location) {
  const defaultHost = "https://localhost/";

  window.location = {
    _url: defaultHost,
    _parsed: new URL(defaultHost), // default, so hostname works
    set href(url) {
      this._url = url;
      this._parsed = new URL(url);
    },
    get href() {
      return this._url;
    },
    get protocol() {
      return this._parsed.protocol;
    },
    get hostname() {
      return this._parsed.hostname;
    },
    get port() {
      return this._parsed.port;
    },
    get host() {
      return this._parsed.hostname + (this._parsed.port ? ':' + this._parsed.port : '');
    },
    get origin() {
      return this._parsed.protocol + '//' + this.host;
    },
    get pathname() {
      return this._parsed.pathname;
    },
    get search() {
      return this._parsed.search;
    },
    get hash() {
      return this._parsed.hash;
    }
  };
}

if (typeof navigator === 'undefined') {
  globalThis.navigator = {
    userAgent: 'V8/Standalone',
    platform: 'V8',
    language: 'en-US',
    // add more properties if needed
  };
}
