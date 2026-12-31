(() => {
  const tell = (what, detail) => document.dispatchEvent(new CustomEvent('thephonemod-' + what, {detail}));
  const instead = (o, name, f) => {
    const old = o[name];
    o[name] = typeof old === 'function' ? new Proxy(old, {apply: (t, self, args) => f(old.bind(self), ...args)}) : f.bind(null, null);
  };

  const TAB = window === top ? %TAB% : null, POP = 'thephonemod-window';
  const send = o => document.dispatchEvent(new CustomEvent(POP, {detail: JSON.stringify(o)}));
  const windows = new Map();
  const denied = () => {
    throw new DOMException('Blocked a frame with origin "' + location.origin + '" from accessing a cross-origin frame.', 'SecurityError');
  };
  const other = (id, name, href, opener) => {
    const s = {closed: false, href, name}, own = {};
    let written = '', soon = 0;
    const near = () => s.href === null ? denied() : s.href;
    const go = u => {
      const to = new URL(u, document.baseURI).href;
      if (/^(about:blank|javascript:)/.test(to)) return;
      s.href = new URL(to).origin === location.origin ? to : null;
      send({k: 'go', id, url: to});
    };
    const where = {assign: go, replace: go, reload: () => send({k: 'reload', id}), toString: near};
    for (const k of ['href', 'origin', 'protocol', 'host', 'hostname', 'port', 'pathname', 'search', 'hash']) {
      Object.defineProperty(where, k, {get: () => k === 'href' ? near() : new URL(near())[k], set: u => k === 'href' ? go(u) : k === 'hash' ? 0 : denied(), enumerable: true});
    }
    const show = () => {
      clearTimeout(soon);
      if (written) go('data:text/html;charset=utf-8,' + encodeURIComponent(written));
      written = '';
    };
    const paper = {
      write(...a) {
        written += a.join('');
        clearTimeout(soon);
        soon = setTimeout(show, 100);
      },
      writeln: (...a) => paper.write(...a, '\n'), open: () => paper, close: show, readyState: 'complete', title: '', body: {}, location: where
    };
    const post = (data, to) => {
      const t = to && typeof to === 'object' ? to.targetOrigin : to;
      send({k: 'message', id, data, to: t === '*' ? t : t === undefined || t === '/' ? location.origin : new URL(t).origin});
    };
    s.w = new Proxy(own, {
      get(o, p) {
        switch (p) {
          case 'closed': return s.closed;
          case 'close': return () => opener ? undefined : (s.closed = true, send({k: 'close', id}));
          case 'focus': return () => send({k: 'focus', id});
          case 'blur': return () => {};
          case 'postMessage': return post;
          case 'location': return where;
          case 'window': case 'self': case 'top': case 'parent': case 'frames': return s.w;
          case 'opener': return opener ? null : window;
          case 'length': return 0;
          case 'then': return undefined;
        }
        if (typeof p === 'symbol') return undefined;
        near();
        if (p in o) return o[p];
        if (p === 'document') return paper;
        if (p === 'name') return s.name;
        return opener ? (...data) => send({k: 'call', id, fn: p, data}) : undefined;
      },
      set(o, p, v) {
        if (p === 'location') go(v);
        else near(), o[p] = v;
        return true;
      },
      has: (o, p) => typeof p === 'string' && p !== 'then'
    });
    windows.set(id, s);
    return s;
  };
  document.addEventListener(POP + '-news', e => {
    const o = JSON.parse(e.detail), s = windows.get(o.id);
    if (!s) return;
    if (o.k === 'message') {
      const m = new MessageEvent('message', {data: o.data, origin: o.from});
      Object.defineProperty(m, 'source', {value: s.w});
      window.dispatchEvent(m);
    } else if (o.k === 'closed') s.closed = true;
    else if (o.k === 'at') s.href = o.url || null;
    else if (o.k === 'go') location.href = o.url;
    else if (o.k === 'reload') location.reload();
    else if (o.k === 'call' && typeof window[o.fn] === 'function') window[o.fn](...o.data);
  });
  if (TAB && TAB.id) {
    window.opener = other(TAB.id, '', TAB.origin === location.origin ? TAB.url : null, true).w;
    if (TAB.name && !window.name) window.name = TAB.name;
  }
  if (window === top) instead(window, 'close', () => TAB ? send({k: 'close', id: TAB.id || ''}) : undefined);

  const inside = name => /^_(self|top|parent)$/i.test(name) || name === window.name || [...document.querySelectorAll('iframe,frame')].some(f => f.name === name);
  const fresh = (name, url, lone) => {
    const id = [...crypto.getRandomValues(new Uint32Array(4))].map(n => n.toString(36)).join('');
    const s = other(id, name, 'about:blank');
    if (url) s.href = new URL(url).origin === location.origin ? url : null;
    send({k: 'open', id, name, lone, url: url || undefined});
    return [id, s];
  };
  const known = name => name && !/^_blank$/i.test(name) ? [...windows].find(([id, s]) => s.name === name && !s.closed) : null;
  instead(window, 'open', (open, url, name, how) => {
    name = name === undefined ? '' : String(name);
    if (name && inside(name)) return open(url, name);
    const to = url ? new URL(url, document.baseURI).href : '', blank = !to || /^about:blank/.test(to), old = known(name);
    if (/\bno(opener|referrer)\b/.test(how || '')) {
      open(to, '_blank', 'noopener');
      return null;
    }
    if (old) {
      if (!blank) old[1].w.location = to;
      else old[1].w.focus();
      return old[1].w;
    }
    return fresh(name, blank ? '' : to)[1].w;
  });

  const posts = (form, by) => {
    const get = k => by && by.getAttribute('form' + k) || form.getAttribute(k);
    const name = get('target') || (document.querySelector('base[target]') || {}).target;
    if (!name || inside(name)) return false;
    const fields = [...new FormData(form, by || undefined)], url = new URL(get('action') || location.href, document.baseURI);
    if (fields.some(f => typeof f[1] !== 'string') || !/^https?:/.test(url.protocol)) return false;
    const id = (known(name) || fresh(name, '', /^_blank$/i.test(name)))[0], post = /^post$/i.test(get('method') || '');
    if (!post) url.search = new URLSearchParams(fields);
    send({k: 'go', id, url: url.href, ...post && {fields, type: get('enctype') || ''}});
    return true;
  };
  HTMLFormElement.prototype.submit = new Proxy(HTMLFormElement.prototype.submit, {apply: (submit, form, a) => {
    if (!posts(form)) Reflect.apply(submit, form, a);
  }});
  addEventListener('submit', e => {
    if (!e.defaultPrevented && e.target instanceof HTMLFormElement && posts(e.target, e.submitter)) e.preventDefault();
  });

  for (const k of ['PaymentRequest', 'PaymentResponse', 'PaymentMethodChangeEvent']) delete window[k];

  let seen = false, missed = 0;
  const stuck = () => {
    const all = [...document.querySelectorAll('video')].filter(v => v.offsetWidth > 100 && v.offsetHeight > 60);
    return all.length > 0 && all.every(v => v.readyState < 2 || !v.videoWidth);
  };
  for (const M of new Set([window.MediaSource, window.ManagedMediaSource])) {
    if (!M) continue;
    instead(M, 'isTypeSupported', (ask, type) => {
      const yes = ask(type);
      if (/^video/i.test(type)) {
        if (yes) seen = true;
        else if (!missed) missed = setTimeout(() => seen || !stuck() || tell('video', 'format'), 6000);
      }
      return yes;
    });
  }
  const locked = () => setTimeout(() => tell('video', 'locked'), 3000);
  if (navigator.requestMediaKeySystemAccess) {
    const ask = navigator.requestMediaKeySystemAccess;
    let given = false, refused = false;
    const check = () => setTimeout(() => !given && tell('video', 'locked'), 3000);
    addEventListener('encrypted', () => refused && check(), true);
    Navigator.prototype.requestMediaKeySystemAccess = new Proxy(ask, {apply: (f, self, a) => {
      const p = Reflect.apply(f, self, a);
      p.then(() => given = true, () => {
        refused = true;
        if (navigator.userActivation && navigator.userActivation.hasBeenActive) check();
      });
      return p;
    }});
    for (const k of ['generateRequest', 'update']) {
      const old = MediaKeySession.prototype[k];
      MediaKeySession.prototype[k] = new Proxy(old, {apply: (f, self, a) => {
        const p = Reflect.apply(f, self, a);
        p.catch(locked);
        return p;
      }});
    }
  }

  if (window.AudioContext) {
    const live = new Set();
    let quiet = [];
    window.AudioContext = new Proxy(AudioContext, {construct: (t, a, n) => {
      const c = Reflect.construct(t, a, n);
      live.add(new WeakRef(c));
      return c;
    }});
    if (window.webkitAudioContext) window.webkitAudioContext = window.AudioContext;
    document.addEventListener('thephonemod-quiet', e => {
      if (e.detail) {
        for (const r of live) {
          const c = r.deref();
          if (!c || c.state === 'closed') live.delete(r);
          else if (c.state === 'running' && !(window.__plmic && window.__plmic.ctx === c)) quiet.push(c), c.suspend();
        }
      } else {
        for (const c of quiet) c.resume().catch(() => 0);
        quiet = [];
      }
    });
  }

  const share = {
    share: data => {
      if (!data || !data.url && !data.text && !data.title) return Promise.reject(new TypeError('Nothing to share'));
      tell('share', JSON.stringify({url: data.url === undefined ? '' : new URL(data.url, document.baseURI).href, text: String(data.text || ''), title: String(data.title || '')}));
      return Promise.resolve();
    },
    canShare: data => !!data && !data.files && !!(data.url || data.text || data.title)
  };
  for (const k in share) Object.defineProperty(Navigator.prototype, k, {value: share[k], configurable: true, writable: true});

  const sound = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'volume'), asked = new WeakMap(), playing = new Set();
  let loud = 1;
  const level = v => sound.set.call(v, (asked.has(v) ? asked.get(v) : 1) * loud);
  const heard = v => {
    for (const r of playing) {
      const o = r.deref();
      if (o === v) return level(v);
      if (!o) playing.delete(r);
    }
    playing.add(new WeakRef(v));
    level(v);
  };
  Object.defineProperty(HTMLMediaElement.prototype, 'volume', {
    ...sound,
    get: new Proxy(sound.get, {apply: (f, v) => asked.has(v) ? asked.get(v) : (Reflect.apply(f, v, []), 1)}),
    set: new Proxy(sound.set, {apply: (f, v, a) => {
      Reflect.apply(f, v, a);
      asked.set(v, Number(a[0]));
      level(v);
    }})
  });
  HTMLMediaElement.prototype.play = new Proxy(HTMLMediaElement.prototype.play, {apply: (f, v, a) => {
    if (v instanceof HTMLMediaElement) heard(v);
    return Reflect.apply(f, v, a);
  }});
  for (const k of ['loadstart', 'play']) document.addEventListener(k, e => e.target instanceof HTMLMediaElement && heard(e.target), true);
  document.addEventListener('thephonemod-loud', e => {
    if (!(e.detail >= 0 && e.detail <= 1)) return;
    loud = e.detail;
    for (const r of playing) if (r.deref()) level(r.deref());
  });

  // we can decode H264 but not encode it
  const pcs = window.RTCPeerConnection && RTCPeerConnection.prototype, makes = pcs && RTCRtpSender.getCapabilities('video');
  const h264 = c => c.mimeType === 'video/H264';
  if (makes && !makes.codecs.some(h264) && /(^|\.)discord\.com$/.test(location.hostname)) {
    const last = pc => {
      for (const t of pc.getTransceivers()) {
        if (t.receiver.track.kind !== 'video' || t.stopped || t.__pl) continue;
        const all = RTCRtpReceiver.getCapabilities('video').codecs;
        try {
          t.setCodecPreferences(all.filter(c => !h264(c)).concat(all.filter(h264)));
          Object.defineProperty(t, '__pl', {value: true});
        } catch (e) {
        }
      }
    };
    const wrap = (on, k, then) => on[k] = new Proxy(on[k], {apply: (f, it, a) => then(it, a, x => Reflect.apply(f, it, x || a))});
    const mid = part => (/^a=mid:(\S+)/m.exec(part) || [])[1];
    const rows = (sdp, n) => sdp.match(new RegExp('^a=(rtpmap|fmtp|rtcp-fb):' + n + ' .*\r\n', 'gm')) || [];
    const parts = sdp => sdp.split(/^(?=m=)/m);
    let offered = '';
    wrap(pcs, 'createOffer', (pc, a, go) => {
      last(pc);
      const o = go();
      if (o && o.then) o.then(d => offered = parts(d.sdp).find(x => x.startsWith('m=video') && / H264\//.test(x)) || offered, () => {});
      return o;
    });

    let plays = null;
    wrap(WebSocket.prototype, 'send', (ws, a, go) => {
      if (typeof a[0] !== 'string' || !a[0].includes('"codecs"')) return go();
      try {
        const m = JSON.parse(a[0]);
        for (const c of m.d.codecs) {
          if (c.name !== 'H264') continue;
          c.encode = false;
          c.decode = true;
          plays = c;
        }
        return go([JSON.stringify(m)]);
      } catch (e) {
        return go();
      }
    });

    // 1:1 calls put their camera on our own line, which has no H264
    wrap(pcs, 'setRemoteDescription', (pc, a, go) => {
      const d = a[0], mine = (pc.localDescription || {}).sdp;
      if (!plays || !mine || !d || d.type !== 'answer' || !d.sdp) return go();
      const both = [plays.payload_type, plays.rtx_payload_type].filter(n => n);
      const lines = both.map(n => rows(offered, n).join('')).join('');
      if (!lines || !rows(offered, both[0]).length) return go();
      const add = (sdp, to) => parts(sdp).map(x => to(x) && !rows(x, both[0]).length ? x.replace(/^m=.*/, l => l + ' ' + both.join(' ')) + lines : x).join('');
      const from = new Set(parts(d.sdp).filter(x => x.startsWith('m=video') && /^a=send(only|recv)/m.test(x)).map(mid));
      const own = add(mine, x => from.has(mid(x)));
      if (own !== mine) pc.setLocalDescription({type: 'offer', sdp: own}).catch(() => {});
      return go([{type: d.type, sdp: add(d.sdp, x => from.has(mid(x)))}, ...a.slice(1)]);
    });
  }

  const media = navigator.mediaDevices;
  if (!media || window.__plmic) return;
  const M = {asked: [], queue: [], queued: 0, off: 0, live: [], ctx: null, dest: null, started: false};
  Object.defineProperty(window, '__plmic', {value: M});
  const list = media.enumerateDevices ? media.enumerateDevices.bind(media) : () => Promise.resolve([]);
  media.getUserMedia = c => {
    c = c || {};
    if (!c.audio && !c.video) return Promise.reject(new TypeError('audio or video is required'));
    if (c.video && !C) return Promise.reject(new DOMException('The phone browser has no camera', 'NotAllowedError'));
    const ask = (on, k, n) => new Promise((yes, no) => {
      on.asked.push([yes, no]);
      tell(k, n);
    });
    const got = [];
    return (async () => {
      try {
        if (c.audio) got.push(...(await ask(M, 'mic', 1)).getTracks());
        if (c.video) got.push(await C.open(c.video, ask));
        return new MediaStream(got);
      } catch (e) {
        for (const t of got) t.stop();
        throw e;
      }
    })();
  };
  const copies = (old, make) => new Proxy(old, {apply: (f, self, a) => make(self, () => Reflect.apply(f, self, a))});
  const ours = t => M.live.includes(t) ? M : C && C.live.includes(t) ? C : null;
  MediaStreamTrack.prototype.clone = copies(MediaStreamTrack.prototype.clone, (t, go) => {
    const on = ours(t), n = go();
    if (on) on.live.push(on === C ? C.dress(n) : n);
    return n;
  });
  MediaStream.prototype.clone = copies(MediaStream.prototype.clone, (s, go) => s.getTracks().some(ours) ? new MediaStream(s.getTracks().map(t => t.clone())) : go());
  if (navigator.permissions) {
    instead(navigator.permissions, 'query', (ask, q) => ask(q).then(s => {
      const on = q && (q.name === 'microphone' ? M : q.name === 'camera' ? C : 0);
      if (on !== 0) Object.defineProperty(s, 'state', {get: () => !on ? 'denied' : on.given ? 'granted' : 'prompt'});
      return s;
    }));
  }
  media.enumerateDevices = () => list().then(l => {
    l = l.filter(d => d.kind === 'audiooutput' && d.deviceId === 'default').map(() => {
      const o = {deviceId: 'default', kind: 'audiooutput', label: M.given ? 'The Phone Mod speaker' : '', groupId: 'thephonemod'};
      return {...o, toJSON: () => o};
    });
    const d = {deviceId: 'default', kind: 'audioinput', label: M.ctx ? 'The Phone Mod microphone' : '', groupId: 'thephonemod'};
    l.push({...d, toJSON: () => d});
    for (const k of C ? ['front', 'back'] : []) {
      const v = {deviceId: k, kind: 'videoinput', label: C.given ? C.names[k] : '', groupId: 'thephonemod'};
      l.push({...v, toJSON: () => v});
    }
    return l;
  });
  const C = %CAMERA% && window === top && window.MediaStreamTrackGenerator ? {asked: [], live: [], which: 'front', names: {front: 'Front Camera', back: 'Back Camera'}, w: 720, h: 1280} : null;
  if (C) {
    Object.defineProperty(window, '__plcam', {value: C});
    const side = n => tell('cam', C.which === 'back' ? n + 4 : n);
    C.dress = t => {
      const as = C.which, rest = {getSettings: () => ({deviceId: as, groupId: 'thephonemod', facingMode: as === 'back' ? 'environment' : 'user', width: C.w, height: C.h, aspectRatio: C.w / C.h, frameRate: 30, resizeMode: 'none'}), getCapabilities: () => ({deviceId: as, groupId: 'thephonemod', facingMode: [as === 'back' ? 'environment' : 'user'], width: {min: 1, max: C.w}, height: {min: 1, max: C.h}, frameRate: {min: 1, max: 30}}), applyConstraints: () => Promise.resolve()};
      for (const k in rest) Object.defineProperty(t, k, {value: rest[k], configurable: true});
      Object.defineProperty(t, 'label', {value: C.names[as], configurable: true});
      return t;
    };
    C.open = (v, ask) => {
      const d = v.deviceId, id = d && (typeof d === 'string' ? d : d.exact || d.ideal), f = v.facingMode && (v.facingMode.exact || v.facingMode.ideal || v.facingMode);
      C.which = [].concat(id || []).includes('back') || !id && f === 'environment' ? 'back' : 'front';
      return ask(C, 'cam', C.which === 'back' ? 5 : 1);
    };
    C.ok = () => {
      C.given = true;
      if (!C.from) {
        C.from = new MediaStreamTrackGenerator({kind: 'video'});
        C.to = C.from.writable.getWriter();
        setInterval(() => {
          const n = C.live.length;
          C.live = C.live.filter(t => t.readyState === 'live');
          if (n && !C.live.length) tell('cam', 0);
        }, 500);
      }
      side(2);
      for (const e of C.asked.splice(0)) {
        const t = C.dress(C.from.clone());
        C.live.push(t);
        e[0](t);
      }
    };
    C.no = () => {
      for (const e of C.asked.splice(0)) e[1](new DOMException('Permission denied', 'NotAllowedError'));
    };
    C.push = async s => {
      if (C.busy || !C.to) return;
      C.busy = true;
      try {
        const b = await createImageBitmap(new Blob([Uint8Array.from(atob(s), c => c.charCodeAt(0))], {type: 'image/jpeg'}));
        const f = new VideoFrame(b, {timestamp: Math.round(performance.now() * 1000)});
        b.close();
        await C.to.write(f);
        C.sent = (C.sent || 0) + 1;
      } finally {
        C.busy = false;
      }
    };
  }
  const build = () => {
    if (M.ctx) return;
    const x = M.ctx = new AudioContext({sampleRate: 48000}), sp = M.sp = x.createScriptProcessor(2048, 1, 1), z = x.createGain();
    M.dest = x.createMediaStreamDestination();
    sp.onaudioprocess = ev => {
      const o = ev.outputBuffer.getChannelData(0);
      let i = 0;
      if (!M.started && M.queued >= 4800) M.started = true;
      while (M.started && i < o.length && M.queue.length) {
        const a = M.queue[0], n = Math.min(a.length - M.off, o.length - i);
        o.set(a.subarray(M.off, M.off + n), i);
        i += n;
        M.off += n;
        M.queued -= n;
        if (M.off >= a.length) M.queue.shift(), M.off = 0;
      }
      if (i < o.length) o.fill(0, i), M.started = false;
    };
    sp.connect(M.dest);
    z.gain.value = 0;
    sp.connect(z);
    z.connect(x.destination);
    if (x.resume) x.resume();
    setInterval(() => {
      const n = M.live.length;
      M.live = M.live.filter(t => t.readyState === 'live');
      if (n && !M.live.length) tell('mic', 0);
    }, 500);
  };
  M.ok = () => {
    M.given = true;
    build();
    for (const e of M.asked.splice(0)) {
      const t = M.dest.stream.getAudioTracks()[0].clone();
      M.live.push(t);
      e[0](new MediaStream([t]));
    }
    tell('mic', 2);
  };
  M.no = () => {
    for (const e of M.asked.splice(0)) e[1](new DOMException('Permission denied', 'NotAllowedError'));
    tell('mic', M.live.length ? 2 : 0);
  };
  M.push = b => {
    if (!M.ctx) return;
    const s = atob(b), n = s.length >> 1, f = new Float32Array(n);
    for (let k = 0; k < n; k++) {
      let v = s.charCodeAt(2 * k) | s.charCodeAt(2 * k + 1) << 8;
      if (v > 32767) v -= 65536;
      f[k] = v / 32768;
    }
    M.queue.push(f);
    M.queued += n;
    while (M.queued > 24000 && M.queue.length > 1) M.queued -= M.queue.shift().length - M.off, M.off = 0;
  };
})();
