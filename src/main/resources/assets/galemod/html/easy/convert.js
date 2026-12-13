'use strict';
/*
 * Turns a script you already have into a block project you can open in the editor:
 *   - Raven B4 scripts (onLoad / onPreUpdate / onPacketSent ..., client.*, modules.register* ...)
 *   - Gale Java scripts (classes extending GaleScript: print, hud, setting, api ...)
 * A small Java parser reads the source; everything it understands becomes blocks (B4 API calls become the B4 API
 * blocks, methods become "my blocks", registered settings become script settings). Anything it cannot turn into
 * blocks stays as a note block with the original code, and is listed in the warnings.
 *
 *   GaleConvert.convert(source, name, catalog) -> {project, warnings, kind}
 */
(function (root) {
  // ===================================================================== tokens
  const KEYWORDS = new Set(('abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while var').split(' '));
  const OPS = ['>>>=', '<<=', '>>=', '>>>', '...', '->', '::', '++', '--', '&&', '||', '==', '!=', '<=', '>=', '+=', '-=', '*=', '/=', '%=', '&=', '|=', '^=', '<<', '>>',
    '(', ')', '{', '}', '[', ']', ';', ',', '.', '@', '=', '>', '<', '!', '~', '?', ':', '+', '-', '*', '/', '&', '|', '^', '%'];
  function tokenize(src) {
    const out = []; let i = 0; const n = src.length;
    while (i < n) {
      const c = src[i];
      if (/\s/.test(c)) { i++; continue; }
      if (c === '/' && src[i + 1] === '/') { while (i < n && src[i] !== '\n') i++; continue; }
      if (c === '/' && src[i + 1] === '*') { const e = src.indexOf('*/', i + 2); i = e < 0 ? n : e + 2; continue; }
      const start = i;
      if (/[A-Za-z_$]/.test(c)) {
        while (i < n && /[A-Za-z0-9_$]/.test(src[i])) i++;
        const v = src.slice(start, i);
        out.push({ t: KEYWORDS.has(v) || v === 'true' || v === 'false' || v === 'null' ? 'kw' : 'id', v: v, s: start, e: i });
        continue;
      }
      if (/[0-9]/.test(c) || (c === '.' && /[0-9]/.test(src[i + 1] || ''))) {
        let text;
        if (c === '0' && /[xX]/.test(src[i + 1] || '')) { i += 2; while (i < n && /[0-9a-fA-F_]/.test(src[i])) i++; text = src.slice(start, i); }
        else if (c === '0' && /[bB]/.test(src[i + 1] || '')) { i += 2; while (i < n && /[01_]/.test(src[i])) i++; text = src.slice(start, i); }
        else {
          while (i < n && /[0-9_]/.test(src[i])) i++;
          if (src[i] === '.' && /[0-9]/.test(src[i + 1] || '')) { i++; while (i < n && /[0-9_]/.test(src[i])) i++; }
          else if (src[i] === '.' && !/[A-Za-z_]/.test(src[i + 1] || '')) i++;
          if (/[eE]/.test(src[i] || '') && /[-+0-9]/.test(src[i + 1] || '')) { i++; if (/[-+]/.test(src[i])) i++; while (i < n && /[0-9]/.test(src[i])) i++; }
          text = src.slice(start, i);
        }
        let suffix = '';
        if (/[lLfFdD]/.test(src[i] || '')) { suffix = src[i].toLowerCase(); i++; }
        const clean = text.replace(/_/g, '');
        let value = /^0[xX]/.test(clean) ? parseInt(clean.slice(2), 16) : /^0[bB]/.test(clean) ? parseInt(clean.slice(2), 2) : Number(clean);
        if (/^0[xX]/.test(clean) && suffix !== 'l' && value > 0x7fffffff) value = value | 0;
        const isFloat = /[.eE]/.test(clean) && !/^0[xX]/.test(clean) || suffix === 'f' || suffix === 'd';
        out.push({ t: 'num', v: value, type: suffix === 'l' ? 'long' : suffix === 'f' ? 'float' : isFloat ? 'double' : 'int', s: start, e: i });
        continue;
      }
      if (c === '"' || c === "'") {
        if (c === '"' && src.startsWith('"""', i)) { const e = src.indexOf('"""', i + 3); const body = src.slice(src.indexOf('\n', i) + 1, e < 0 ? n : e); i = e < 0 ? n : e + 3; out.push({ t: 'str', v: body, s: start, e: i }); continue; }
        i++; let v = '';
        while (i < n && src[i] !== c) {
          if (src[i] === '\\') {
            const x = src[i + 1]; i += 2;
            if (x === 'n') v += '\n'; else if (x === 't') v += '\t'; else if (x === 'r') v += '\r'; else if (x === 'b') v += '\b'; else if (x === 'f') v += '\f'; else if (x === '0') v += '\0';
            else if (x === 'u') { while (src[i] === 'u') i++; v += String.fromCharCode(parseInt(src.substr(i, 4), 16)); i += 4; }
            else v += x;
          } else v += src[i++];
        }
        i++;
        out.push({ t: c === '"' ? 'str' : 'chr', v: v, s: start, e: i });
        continue;
      }
      const op = OPS.find(o => src.startsWith(o, i));
      if (!op) { i++; continue; }
      out.push({ t: 'op', v: op, s: start, e: i + op.length }); i += op.length;
    }
    out.push({ t: 'eof', v: '', s: n, e: n });
    return out;
  }

  // ===================================================================== parser (the part of Java scripts use)
  const PRIMS = new Set(['boolean', 'byte', 'short', 'int', 'long', 'char', 'float', 'double', 'void', 'var']);
  function Parser(src) {
    this.src = src; this.toks = tokenize(src); this.i = 0;
  }
  Parser.prototype = {
    peek(k) { return this.toks[Math.min(this.i + (k || 0), this.toks.length - 1)]; },
    next() { return this.toks[this.i++]; },
    is(v, k) { const t = this.peek(k); return (t.t === 'op' || t.t === 'kw') && t.v === v; },
    accept(v) { if (this.is(v)) { this.i++; return true; } return false; },
    expect(v) { if (!this.accept(v)) throw this.error('需要 “' + v + '”'); },
    error(msg) { const t = this.peek(); const line = this.src.slice(0, t.s).split('\n').length; const e = new Error('第 ' + line + ' 行：' + msg + '（遇到 “' + (t.v || '文件结尾') + '”）'); e.javaParse = true; return e; },
    text(s, e) { return this.src.slice(s, e).trim(); },
    skipAnnotations() { while (this.is('@') && !this.is('interface', 1)) { this.next(); this.qualified(); if (this.is('(')) this.skipBalanced('(', ')'); } },
    skipModifiers() {
      const mods = new Set();
      for (;;) {
        this.skipAnnotations();
        const t = this.peek();
        if (t.t === 'kw' && ['public', 'private', 'protected', 'static', 'final', 'abstract', 'synchronized', 'native', 'transient', 'volatile', 'strictfp', 'default'].includes(t.v) && !(t.v === 'default' && this.is(':', 1))) { mods.add(t.v); this.i++; continue; }
        return mods;
      }
    },
    skipBalanced(open, close) {
      let depth = 0;
      do { const t = this.next(); if (t.t === 'eof') throw this.error('括号没有配对'); if (t.t === 'op' && t.v === open) depth++; else if (t.t === 'op' && t.v === close) depth--; } while (depth > 0);
    },
    qualified() { let n = this.next().v; while (this.is('.') && this.peek(1).t === 'id') { this.next(); n += '.' + this.next().v; } return n; },
    // a '>' that closes type arguments: '>>' and '>>>' are split
    closeAngle() {
      const t = this.peek();
      if (t.t === 'op' && t.v === '>') { this.i++; return; }
      if (t.t === 'op' && (t.v === '>>' || t.v === '>>>' || t.v === '>=' || t.v === '>>=')) { t.v = t.v.slice(1); t.s++; return; }
      throw this.error('需要 “>”');
    },
    typeArgs() {
      if (!this.is('<')) return '';
      this.next(); const args = [];
      if (this.is('>')) { this.next(); return '<>'; }
      for (;;) {
        if (this.accept('?')) { if (this.accept('extends') || this.accept('super')) args.push(this.type()); else args.push('Object'); }
        else args.push(this.type());
        if (!this.accept(',')) break;
      }
      this.closeAngle();
      return '<' + args.join(',') + '>';
    },
    type() {
      this.skipAnnotations();
      const t = this.peek();
      let name;
      if (t.t === 'kw' && PRIMS.has(t.v)) { this.i++; name = t.v; }
      else if (t.t === 'id') { name = this.next().v; this.typeArgs(); while (this.is('.') && this.peek(1).t === 'id') { this.next(); name = this.next().v; this.typeArgs(); } }
      else throw this.error('需要类型');
      while (this.is('[') && this.is(']', 1)) { this.i += 2; name += '[]'; }
      if (this.is('...')) { this.next(); name += '[]'; }
      return name;
    },
    // try to read "Type name" (a declaration): returns the type or null, leaving the position as it was when not
    tryDeclStart() {
      const save = this.i;
      try {
        if (this.is('final')) this.next();
        this.skipAnnotations();
        const t = this.peek();
        if (!(t.t === 'id' || (t.t === 'kw' && PRIMS.has(t.v)))) { this.i = save; return null; }
        const type = this.type();
        const n = this.peek(), after = this.peek(1);
        if (n.t === 'id' && after.t === 'op' && ['=', ';', ',', ':', '['].includes(after.v)) return type;
      } catch (e) { /* not a declaration */ }
      this.i = save; return null;
    },
    unit() {
      // B4 scripts are bodies (fields and methods) without a class around them; Gale scripts are a class
      const members = [];
      let className = null, superName = null;
      while (this.is('package') || this.is('import')) { while (!this.accept(';')) this.next(); }
      const save = this.i;
      this.skipModifiers();
      if (this.is('class')) {
        this.next(); className = this.next().v; this.typeArgs();
        if (this.accept('extends')) superName = this.type();
        if (this.accept('implements')) { do this.type(); while (this.accept(',')); }
        this.expect('{');
        this.members(members, '}');
        this.expect('}');
      } else { this.i = save; this.members(members, null); }
      return { className, superName, members };
    },
    members(out, end) {
      while (!(end ? this.is(end) : this.peek().t === 'eof')) {
        if (this.accept(';')) continue;
        const start = this.peek().s;
        const mods = this.skipModifiers();
        if (this.is('{')) { const body = this.block(); out.push({ k: 'init', body, static: mods.has('static') }); continue; }
        if (this.is('class') || this.is('interface') || this.is('enum') || (this.is('@') && this.is('interface', 1))) {
          while (!this.is('{')) this.next();
          this.skipBalanced('{', '}');
          out.push({ k: 'skipped', what: '内部类', src: this.text(start, this.toks[this.i - 1].e) });
          continue;
        }
        if (this.is('<')) this.typeArgs();
        // constructor
        if (this.peek().t === 'id' && this.is('(', 1)) {
          const name = this.next().v; const params = this.params(); this.throwsClause();
          const body = this.block(); out.push({ k: 'method', name, ret: 'void', params, body, ctor: true, src: this.text(start, this.toks[this.i - 1].e) });
          continue;
        }
        const type = this.type();
        const name = this.next();
        if (name.t !== 'id') throw this.error('需要名字');
        if (this.is('(')) {
          const params = this.params(); this.throwsClause();
          let body = null;
          if (this.is('{')) body = this.block(); else this.expect(';');
          out.push({ k: 'method', name: name.v, ret: type, params, body, src: this.text(start, this.toks[this.i - 1].e) });
          continue;
        }
        // fields: Type a = 1, b;
        let n = name.v;
        for (;;) {
          let t = type; while (this.accept('[')) { this.expect(']'); t += '[]'; }
          let init = null;
          if (this.accept('=')) init = this.is('{') ? this.arrayInit() : this.expr();
          out.push({ k: 'field', name: n, type: t, init, static: mods.has('static'), final: mods.has('final') });
          if (!this.accept(',')) break;
          n = this.next().v;
        }
        this.expect(';');
      }
    },
    throwsClause() { if (this.accept('throws')) { do this.type(); while (this.accept(',')); } },
    params() {
      this.expect('(');
      const out = [];
      while (!this.is(')')) {
        this.skipModifiers();
        let t = this.type(); const n = this.next().v;
        while (this.accept('[')) { this.expect(']'); t += '[]'; }
        out.push({ type: t, name: n });
        if (!this.accept(',')) break;
      }
      this.expect(')');
      return out;
    },
    block() {
      this.expect('{');
      const body = [];
      while (!this.is('}')) { if (this.peek().t === 'eof') throw this.error('缺少 “}”'); body.push(this.statement()); }
      this.expect('}');
      return { k: 'block', body };
    },
    statement() {
      const start = this.peek().s;
      const wrap = st => { st.src = this.text(start, this.toks[this.i - 1].e); return st; };
      if (this.is('{')) return wrap(this.block());
      if (this.accept(';')) return { k: 'empty' };
      if (this.peek().t === 'id' && this.is(':', 1)) { this.i += 2; return this.statement(); }
      if (this.accept('if')) { this.expect('('); const c = this.expr(); this.expect(')'); const t = this.statement(); const f = this.accept('else') ? this.statement() : null; return wrap({ k: 'if', c, t, f }); }
      if (this.accept('while')) { this.expect('('); const c = this.expr(); this.expect(')'); return wrap({ k: 'while', c, body: this.statement() }); }
      if (this.accept('do')) { const body = this.statement(); this.expect('while'); this.expect('('); const c = this.expr(); this.expect(')'); this.expect(';'); return wrap({ k: 'do', c, body }); }
      if (this.accept('for')) {
        this.expect('(');
        const save = this.i;
        const declType = this.tryDeclStart();
        if (declType && this.peek(1).t === 'op' && this.peek(1).v === ':') {
          const name = this.next().v; this.expect(':'); const iter = this.expr(); this.expect(')');
          return wrap({ k: 'foreach', type: declType, name, iter, body: this.statement() });
        }
        this.i = save;
        const init = [];
        if (!this.is(';')) {
          const dt = this.tryDeclStart();
          if (dt) init.push(this.varDecl(dt));
          else { do init.push({ k: 'expr', e: this.expr() }); while (this.accept(',')); }
        }
        this.expect(';');
        const c = this.is(';') ? null : this.expr(); this.expect(';');
        const update = [];
        if (!this.is(')')) { do update.push({ k: 'expr', e: this.expr() }); while (this.accept(',')); }
        this.expect(')');
        return wrap({ k: 'for', init, c, update, body: this.statement() });
      }
      if (this.accept('return')) { const e = this.is(';') ? null : this.expr(); this.expect(';'); return wrap({ k: 'return', e }); }
      if (this.accept('break')) { if (this.peek().t === 'id') this.next(); this.expect(';'); return wrap({ k: 'break' }); }
      if (this.accept('continue')) { if (this.peek().t === 'id') this.next(); this.expect(';'); return wrap({ k: 'continue' }); }
      if (this.accept('throw')) { this.expr(); this.expect(';'); return wrap({ k: 'throw' }); }
      if (this.accept('synchronized')) { this.expect('('); this.expr(); this.expect(')'); return wrap({ k: 'sync', body: this.block() }); }
      if (this.accept('assert')) { while (!this.accept(';')) this.next(); return { k: 'empty' }; }
      if (this.accept('try')) {
        if (this.is('(')) this.skipBalanced('(', ')');
        const body = this.block(); const catches = []; let fin = null;
        while (this.accept('catch')) { this.expect('('); this.skipModifiers(); this.type(); while (this.accept('|')) this.type(); const n = this.next().v; this.expect(')'); catches.push({ name: n, body: this.block() }); }
        if (this.accept('finally')) fin = this.block();
        return wrap({ k: 'try', body, catches, fin });
      }
      if (this.accept('switch')) {
        this.expect('('); const e = this.expr(); this.expect(')'); this.expect('{');
        const cases = []; let cur = null;
        while (!this.accept('}')) {
          if (this.accept('case')) {
            const labels = []; do labels.push(this.ternary()); while (this.accept(','));
            if (!this.accept(':')) this.expect('->');
            cur = { labels, body: [] }; cases.push(cur); continue;
          }
          if (this.is('default') && (this.is(':', 1) || this.is('->', 1))) { this.next(); this.next(); cur = { labels: null, body: [] }; cases.push(cur); continue; }
          if (!cur) throw this.error('switch 里需要 case');
          cur.body.push(this.statement());
        }
        return wrap({ k: 'switch', e, cases });
      }
      if (this.is('class') || this.is('interface') || this.is('enum')) { while (!this.is('{')) this.next(); this.skipBalanced('{', '}'); return wrap({ k: 'unsupported', what: '局部类' }); }
      const dt = this.tryDeclStart();
      if (dt) { const d = this.varDecl(dt); this.expect(';'); return wrap(d); }
      const e = this.expr(); this.expect(';');
      return wrap({ k: 'expr', e });
    },
    varDecl(type) {
      const decls = [];
      do {
        const n = this.next().v; let t = type;
        while (this.accept('[')) { this.expect(']'); t += '[]'; }
        let init = null;
        if (this.accept('=')) init = this.is('{') ? this.arrayInit() : this.expr();
        decls.push({ name: n, type: t, init });
      } while (this.accept(','));
      return { k: 'var', decls };
    },
    arrayInit() {
      const s = this.peek().s; this.expect('{'); const items = [];
      while (!this.is('}')) { items.push(this.is('{') ? this.arrayInit() : this.expr()); if (!this.accept(',')) break; }
      this.expect('}');
      return { k: 'arrayInit', items, src: this.text(s, this.toks[this.i - 1].e) };
    },
    // ---- expressions, by precedence
    expr() {
      const s = this.peek().s;
      const lambda = this.tryLambda(); if (lambda) return lambda;
      const left = this.ternary();
      const t = this.peek();
      if (t.t === 'op' && ['=', '+=', '-=', '*=', '/=', '%=', '&=', '|=', '^=', '<<=', '>>=', '>>>='].includes(t.v)) {
        this.next(); const v = this.expr();
        return { k: 'assign', op: t.v, t: left, v, src: this.text(s, this.toks[this.i - 1].e) };
      }
      return left;
    },
    tryLambda() {
      const s = this.peek().s;
      if (this.peek().t === 'id' && this.is('->', 1)) { this.i += 2; if (this.is('{')) this.block(); else this.expr(); return { k: 'lambda', src: this.text(s, this.toks[this.i - 1].e) }; }
      if (this.is('(')) {
        let j = this.i + 1, depth = 1;
        while (depth > 0 && this.toks[j].t !== 'eof') { const t = this.toks[j]; if (t.t === 'op' && t.v === '(') depth++; if (t.t === 'op' && t.v === ')') depth--; j++; }
        if (this.toks[j] && this.toks[j].t === 'op' && this.toks[j].v === '->') { this.i = j + 1; if (this.is('{')) this.block(); else this.expr(); return { k: 'lambda', src: this.text(s, this.toks[this.i - 1].e) }; }
      }
      return null;
    },
    ternary() {
      const s = this.peek().s;
      const c = this.binary(0);
      if (this.accept('?')) { const a = this.ternaryBranch(); this.expect(':'); const b = this.ternaryBranch(); return { k: 'cond', c, a, b, src: this.text(s, this.toks[this.i - 1].e) }; }
      return c;
    },
    ternaryBranch() { const l = this.tryLambda(); return l || this.ternary(); },
    binary(level) {
      const LEVELS = [['||'], ['&&'], ['|'], ['^'], ['&'], ['==', '!='], ['<', '>', '<=', '>=', 'instanceof'], ['<<', '>>', '>>>'], ['+', '-'], ['*', '/', '%']];
      if (level >= LEVELS.length) return this.unary();
      const s = this.peek().s;
      let left = this.binary(level + 1);
      for (;;) {
        const t = this.peek();
        if (!((t.t === 'op' || t.t === 'kw') && LEVELS[level].includes(t.v))) return left;
        this.next();
        if (t.v === 'instanceof') { const type = this.type(); if (this.peek().t === 'id') this.next(); left = { k: 'inst', e: left, type, src: this.text(s, this.toks[this.i - 1].e) }; continue; }
        const right = this.binary(level + 1);
        left = { k: 'bin', op: t.v, l: left, r: right, src: this.text(s, this.toks[this.i - 1].e) };
      }
    },
    unary() {
      const s = this.peek().s;
      const t = this.peek();
      if (t.t === 'op' && ['+', '-', '!', '~'].includes(t.v)) { this.next(); const e = this.unary(); return { k: 'unary', op: t.v, e, src: this.text(s, this.toks[this.i - 1].e) }; }
      if (t.t === 'op' && (t.v === '++' || t.v === '--')) { this.next(); const e = this.unary(); return { k: 'pre', op: t.v, e, src: this.text(s, this.toks[this.i - 1].e) }; }
      if (this.is('(')) {
        const cast = this.tryCast();
        if (cast) return cast;
      }
      return this.postfix();
    },
    tryCast() {
      const save = this.i, s = this.peek().s;
      try {
        this.next();
        const t = this.peek();
        if (!(t.t === 'id' || (t.t === 'kw' && PRIMS.has(t.v)))) { this.i = save; return null; }
        const type = this.type();
        while (this.accept('&')) this.type();
        if (!this.accept(')')) { this.i = save; return null; }
        const n = this.peek();
        const primitive = PRIMS.has(type.replace(/\[\]/g, ''));
        const startsOperand = n.t === 'id' || n.t === 'num' || n.t === 'str' || n.t === 'chr' || (n.t === 'kw' && ['this', 'new', 'true', 'false', 'null', 'super'].includes(n.v)) || (n.t === 'op' && ['(', '!', '~'].includes(n.v)) || (primitive && n.t === 'op' && ['-', '+', '++', '--'].includes(n.v));
        if (!startsOperand) { this.i = save; return null; }
        const lam = this.tryLambda();
        if (lam) return { k: 'cast', type, e: lam, src: this.text(s, this.toks[this.i - 1].e) };
        const e = this.unary();
        return { k: 'cast', type, e, src: this.text(s, this.toks[this.i - 1].e) };
      } catch (err) { this.i = save; return null; }
    },
    postfix() {
      const s = this.peek().s;
      let e = this.primary();
      for (;;) {
        if (this.is('.')) {
          this.next();
          if (this.is('<')) this.typeArgs();
          const n = this.next();
          if (n.t === 'kw' && n.v === 'class') { e = { k: 'classLit', src: this.text(s, this.toks[this.i - 1].e) }; continue; }
          if (n.t === 'kw' && n.v === 'new') { e = this.creator(s); continue; }
          if (this.is('(')) { const args = this.args(); e = { k: 'call', obj: e, n: n.v, args, src: this.text(s, this.toks[this.i - 1].e) }; }
          else e = { k: 'field', obj: e, n: n.v, src: this.text(s, this.toks[this.i - 1].e) };
          continue;
        }
        if (this.is('::')) { this.next(); this.next(); e = { k: 'lambda', src: this.text(s, this.toks[this.i - 1].e) }; continue; }
        if (this.is('[')) { this.next(); const i = this.expr(); this.expect(']'); e = { k: 'index', arr: e, i, src: this.text(s, this.toks[this.i - 1].e) }; continue; }
        if (this.is('++') || this.is('--')) { const op = this.next().v; e = { k: 'post', op, e, src: this.text(s, this.toks[this.i - 1].e) }; continue; }
        return e;
      }
    },
    args() {
      this.expect('('); const out = [];
      while (!this.is(')')) { out.push(this.expr()); if (!this.accept(',')) break; }
      this.expect(')'); return out;
    },
    creator(s) {
      this.skipAnnotations();
      let type;
      const t0 = this.peek();
      if (t0.t === 'kw' && PRIMS.has(t0.v)) { this.i++; type = t0.v; }
      else { type = this.next().v; this.typeArgs(); while (this.is('.') && this.peek(1).t === 'id') { this.next(); type = this.next().v; this.typeArgs(); } }
      if (this.is('[')) {
        const dims = []; let base = type;
        while (this.is('[')) { this.next(); if (this.is(']')) { this.next(); base += '[]'; continue; } dims.push(this.expr()); this.expect(']'); base += '[]'; }
        const init = this.is('{') ? this.arrayInit() : null;
        return { k: 'newArray', type: base, dims, init, src: this.text(s, this.toks[this.i - 1].e) };
      }
      const args = this.args();
      let body = false;
      if (this.is('{')) { this.skipBalanced('{', '}'); body = true; }
      return { k: 'new', type, args, body, src: this.text(s, this.toks[this.i - 1].e) };
    },
    primary() {
      const s = this.peek().s;
      const t = this.next();
      if (t.t === 'num') return { k: 'lit', v: t.v, type: t.type, src: this.text(s, t.e) };
      if (t.t === 'str') return { k: 'lit', v: t.v, type: 'String', src: this.text(s, t.e) };
      if (t.t === 'chr') return { k: 'lit', v: t.v, type: 'char', src: this.text(s, t.e) };
      if (t.t === 'kw') {
        if (t.v === 'true' || t.v === 'false') return { k: 'lit', v: t.v === 'true', type: 'boolean', src: t.v };
        if (t.v === 'null') return { k: 'lit', v: null, type: 'null', src: 'null' };
        if (t.v === 'this' || t.v === 'super') { if (this.is('(')) { this.args(); return { k: 'lambda', src: this.text(s, this.toks[this.i - 1].e) }; } return { k: 'this', src: t.v }; }
        if (t.v === 'new') return this.creator(s);
        if (PRIMS.has(t.v)) { while (this.accept('[')) this.expect(']'); if (this.accept('.')) this.next(); return { k: 'classLit', src: this.text(s, this.toks[this.i - 1].e) }; }
      }
      if (t.t === 'id') {
        if (this.is('(')) { const args = this.args(); return { k: 'call', obj: null, n: t.v, args, src: this.text(s, this.toks[this.i - 1].e) }; }
        return { k: 'name', n: t.v, src: t.v };
      }
      if (t.t === 'op' && t.v === '(') { const e = this.expr(); this.expect(')'); return e; }
      if (t.t === 'op' && t.v === '{') { this.i--; return this.arrayInit(); }
      this.i--;
      throw this.error('看不懂这里');
    }
  };

  // ===================================================================== conversion
  const NUMERIC = new Set(['byte', 'short', 'int', 'long', 'char', 'float', 'double', 'Integer', 'Long', 'Short', 'Byte', 'Double', 'Float', 'Number']);
  const INTEGRAL = new Set(['byte', 'short', 'int', 'long', 'char', 'Integer', 'Long', 'Short', 'Byte']);
  const B4_NAMESPACES = new Set(['client', 'render', 'world', 'keybinds', 'modules', 'inventory', 'util', 'gl', 'config', 'bridge']);
  const MATH = { abs: 1, floor: 1, ceil: 1, round: 1, sqrt: 1, pow: 2, min: 2, max: 2, sin: 1, cos: 1, tan: 1, asin: 1, acos: 1, atan: 1, atan2: 2, toRadians: 1, toDegrees: 1, hypot: 2, signum: 1, log: 1, exp: 1, random: 0 };
  const PLAYER_STATE = { x: 'x', y: 'y', z: 'z', yaw: 'yaw', pitch: 'pitch', onGround: 'onGround', isSprinting: 'sprinting', isSneaking: 'sneaking' };
  const PLAYER_STATE_TYPES = { x: 'double', y: 'double', z: 'double', yaw: 'float', pitch: 'float', onGround: 'boolean', isSprinting: 'boolean', isSneaking: 'boolean' };
  // B4 event methods: the block event, what each parameter is, and whether "return false" cancels
  const B4_EVENTS = {
    onEnable: { event: 'enable' }, onDisable: { event: 'disable' },
    onPreUpdate: { event: 'update' }, onPostMotion: { event: 'postUpdate' }, onPostPlayerInput: { event: 'input' },
    onPreMotion: { event: 'motion', params: ['$state'] },
    onRenderTick: { event: 'render', params: [{ op: 'event', name: 'partialTicks', type: 'float' }] },
    onRenderWorld: { event: 'worldRender', params: [{ op: 'event', name: 'partialTicks', type: 'float' }] },
    onPacketSent: { event: 'packetSend', params: [{ op: 'event', name: 'packet', type: 'CPacket' }], cancel: true },
    onPacketReceived: { event: 'packetReceive', params: [{ op: 'event', name: 'packet', type: 'SPacket' }], cancel: true },
    onChat: { event: 'chat', params: [{ op: 'event', name: 'message', type: 'String' }, { op: 'event', name: 'type', type: 'int' }], cancel: true },
    onMouse: { event: 'mouse', params: [{ op: 'event', name: 'button', type: 'int' }, { op: 'event', name: 'pressed', type: 'boolean' }], cancel: true },
    onKey: { event: 'key', params: [{ op: 'event', name: 'keyName', type: 'String' }, { op: 'event', name: 'key', type: 'int' }, { lit: true, type: 'boolean' }, { lit: false, type: 'boolean' }] },
    onWorldJoin: { event: 'join', params: [{ api: 'b4:client.getPlayer()', type: 'Entity' }] },
    onGuiUpdate: { event: 'screen', params: [{ op: 'event', name: 'screenName', type: 'String' }, { lit: true, type: 'boolean' }] }
  };
  const GALE_EVENTS = { onEnable: 'enable', onDisable: 'disable', onTick: 'tick', onRender: 'render', onKey: 'key', onChat: 'chat', onJoin: 'join' };
  const GALE_DRAW = { rect: ['x', 'y', 'width', 'height', 'color'], rounded: ['x', 'y', 'width', 'height', 'radius', 'color'], gradient: ['x', 'y', 'width', 'height', 'color', 'bottom'], circle: ['x', 'y', 'radius', 'color'], scaledText: ['text', 'x', 'y', 'scale', 'color'] };

  function Converter(source, name, catalog, defs) {
    this.source = source; this.name = name; this.defs = defs || {};
    this.warnings = []; this.temp = 0;
    this.static = {}; this.methods = {}; this.ctors = {}; this.fieldsOf = {}; this.parents = {};
    (catalog.classes || []).forEach(c => { if (c.parent) this.parents[c.cls] = c.parent; });
    (catalog.b4 || []).forEach(e => {
      const argc = e.params.length - (e.target ? 1 : 0);
      if (e.kind === 'static') (this.static[e.cls + '.' + e.name] = this.static[e.cls + '.' + e.name] || []).push(e);
      else if (e.kind === 'method') (this.methods[e.cls + '.' + e.name] = this.methods[e.cls + '.' + e.name] || []).push(e);
      else if (e.kind === 'new') (this.ctors[e.cls] = this.ctors[e.cls] || []).push(e);
      else if (e.kind === 'field') this.fieldsOf[e.cls + '.' + e.name] = e;
      e.argc = argc;
    });
    this.gale = new Set((catalog.gale || []).map(g => g.name));
  }
  const N = (op, args, extra) => Object.assign({ op, args: args || {} }, extra || {});
  const lit = v => v;
  Converter.prototype = {
    warn(msg, node) { const w = msg + (node && node.src ? '：' + node.src.replace(/\s+/g, ' ').slice(0, 120) : ''); if (!this.warnings.includes(w)) this.warnings.push(w); },
    note(node, why) { this.warn(why || '没法变成积木，留作备注', node); return N('note', { text: (why ? '（' + why + '）' : '') + (node && node.src ? node.src.replace(/\s+/g, ' ').slice(0, 300) : '') }); },
    tmp(base) { return '__' + base + (++this.temp); },
    has(op) { return !!this.defs[op] || !/^(api|do):/.test(op); },
    // ---- scopes and types
    push() { this.scopes.push(new Map()); },
    pop() { this.scopes.pop(); },
    declare(n, t, field) { this.scopes[this.scopes.length - 1].set(n, { t, v: field || !this.prefix ? n : this.prefix + n }); },
    lookup(n) { for (let i = this.scopes.length - 1; i >= 0; i--) if (this.scopes[i].has(n)) return this.scopes[i].get(n).t; return undefined; },
    varName(n) { for (let i = this.scopes.length - 1; i >= 0; i--) if (this.scopes[i].has(n)) return this.scopes[i].get(n).v; return n; },
    // parameters the method changes itself (they need a variable); the others are read from the block's arguments
    assigned(body, names) {
      const out = new Set();
      (function walk(x) { if (Array.isArray(x)) { x.forEach(walk); return; } if (!x || typeof x !== 'object') return;
        if ((x.k === 'assign' && x.t && x.t.k === 'name') && names.has(x.t.n)) out.add(x.t.n);
        if ((x.k === 'pre' || x.k === 'post') && x.e && x.e.k === 'name' && names.has(x.e.n)) out.add(x.e.n);
        Object.keys(x).forEach(k => { if (k !== 'src') walk(x[k]); }); })(body);
      return out;
    },
    isNum(t) { return !!t && NUMERIC.has(t); },
    isInt(t) { return !!t && INTEGRAL.has(t); },
    isB4(t) { return !!t && (!!this.ctors[t] || Object.keys(this.fieldsOf).some(k => k.startsWith(t + '.')) || Object.keys(this.methods).some(k => k.startsWith(t + '.')) || this.parents[t] !== undefined); },
    lineage(t) { const out = []; for (let c = t; c && out.length < 8; c = this.parents[c]) out.push(c); return out; },
    defaultValue(t) { if (t === 'boolean' || t === 'Boolean') return false; if (this.isNum(t)) return 0; return ''; },
    // ---- choose one of a set of API entries by argument count and types
    pick(list, args, types) {
      if (!list) return null;
      const fit = list.filter(e => e.argc === args.length);
      if (fit.length <= 1) return fit[0] || null;
      let best = null, score = -1;
      fit.forEach(e => {
        const ps = e.params.slice(e.target ? 1 : 0); let s = 0;
        ps.forEach((p, i) => { const t = types[i]; if (!t) return; if (p === t) s += 3; else if (NUMERIC.has(p) && this.isNum(t)) s += 2; else if ((p === 'String') === (t === 'String')) s += 1; });
        if (s > score) { score = s; best = e; }
      });
      return best;
    },
    // ===================================================================== whole script
    convert() {
      const unit = new Parser(this.source).unit();
      this.kind = unit.superName === 'GaleScript' ? 'gale' : 'b4';
      const project = { version: 1, title: this.name, category: 'SCRIPTS', description: this.kind === 'b4' ? '从 Raven B4 脚本转成的积木' : '从 Java 脚本转成的积木', settings: [], functions: [], stacks: [] };
      this.project = project;
      this.scopes = [new Map()];
      this.fields = new Map(); this.fieldInits = {};
      this.own = {}; this.ownByName = {};
      const stacks = {};
      const add = (event, body) => { (stacks[event] = stacks[event] || []).push(...body); };
      unit.members.forEach(m => {
        if (m.k === 'field') { this.fields.set(m.name, m.type); this.declare(m.name, m.type, true); this.fieldInits[m.name] = m.init; }
        if (m.k === 'skipped') this.warn('跳过了' + m.what, m);
      });
      // which methods are events, which become "my blocks"
      const methods = unit.members.filter(m => m.k === 'method' && m.body && !m.ctor);
      // methods the script calls itself (an event method called from code becomes a my-block too)
      const called = new Set();
      (function walk(x) { if (Array.isArray(x)) { x.forEach(walk); return; } if (!x || typeof x !== 'object') return; if (x.k === 'call' && (!x.obj || x.obj.k === 'this')) called.add(x.n + '/' + x.args.length); Object.keys(x).forEach(k => { if (k !== 'src') walk(x[k]); }); })(methods.map(m => m.body).concat(unit.members.filter(m => m.k === 'field').map(f => f.init)));
      const becomesBlock = m => { const ev = this.isEvent(m); return !(ev && (m.name === 'onLoad' || ev.event === 'meta' || ev.event === 'onEvent' || !called.has(m.name + '/' + m.params.length))); };
      const blocks = methods.filter(becomesBlock);
      blocks.forEach(m => {
        const count = blocks.filter(x => x.name === m.name).length;
        const blockName = count > 1 ? m.name + '_' + m.params.length : m.name;
        const info = { m, blockName, ret: this.blockType(m.ret), params: m.params.map(p => ({ name: p.name, type: this.blockType(p.type), java: p.type })) };
        this.own[m.name + '/' + m.params.length] = info; (this.ownByName[m.name] = this.ownByName[m.name] || []).push(info);
      });
      // settings (B4: modules.register* in onLoad; Gale: settings()), category, description
      if (this.kind === 'gale') this.galeMeta(methods);
      // fields start with their values when the script is turned on (B4: when it loads)
      const init = [];
      unit.members.filter(m => m.k === 'field').forEach(f => {
        const v = f.init ? this.value(f.init, f.type) : this.defaultValue(f.type);
        init.push(N('set', { name: f.name, value: v.node !== undefined ? v.node : v }));
      });
      unit.members.filter(m => m.k === 'init').forEach(b => init.push(...this.block(b.body)));
      if (unit.members.some(m => m.k === 'field')) this.warn('字段在每次开启脚本时设成初始值（B4 是加载脚本时一次）');
      // the methods
      this.inEvent = null;
      methods.forEach(m => {
        if (this.kind === 'b4' && m.name === 'onLoad') { this.inEvent = { event: 'enable' }; init.push(...this.withParams(m, [], () => this.onLoad(m.body))); return; }
        const ev = this.isEvent(m);
        if (ev) {
          this.inEvent = ev;
          if (this.kind === 'gale' && m.name === 'onEvent') { this.galeOnEvent(m, add); return; }
          if (this.kind === 'gale' && ['settings', 'category', 'description'].includes(m.name)) return;
          const own = this.own[m.name + '/' + m.params.length];
          const body = this.withParams(m, ev.params || [], () => {
            if (!own) return this.block(m.body);
            const r = this.unqualified({ k: 'call', obj: null, n: m.name, args: m.params.map(p => ({ k: 'name', n: p.name, src: p.name })), src: m.name }, () => m.params.map(p => this.nameValue({ k: 'name', n: p.name })), true).node;
            if (!/^result:/.test(r.op)) return [r];
            // the event's method gives true / false: false cancels the event (as in B4)
            if (ev.cancel && own.ret === 'boolean') return [N('if', { condition: N('not', { value: r }) }, { body: [N('editEvent', { name: 'cancelled', value: true })], otherwise: [] })];
            return [Object.assign({}, r, { op: 'custom:' + r.op.slice(7) })];
          });
          add(ev.event, body);
          return;
        }
      });
      this.inEvent = null;
      Object.values(this.own).forEach(info => this.ownFunction(info));
      if (init.length) stacks.enable = init.concat(stacks.enable || []);
      unit.members.filter(m => m.k === 'method' && m.ctor).forEach(m => this.warn('构造方法没有转换', m));
      // stacks laid out in two columns (the editor's 整理 tidies them)
      let i = 0;
      Object.keys(stacks).forEach(event => { project.stacks.push({ event, body: stacks[event], x: 35 + (i % 2) * 620, y: 35 + Math.floor(i / 2) * 520 }); i++; });
      project.functions.forEach((f, j) => { f.x = 1300; f.y = 35 + j * 320; });
      return { project, warnings: this.warnings, kind: this.kind };
    },
    isEvent(m) {
      if (this.kind === 'gale') {
        if (GALE_EVENTS[m.name] && m.params.length === 0) return { event: GALE_EVENTS[m.name] };
        if (m.name === 'onEvent' && m.params.length === 1) return { event: 'onEvent' };
        if (['settings', 'category', 'description'].includes(m.name) && m.params.length === 0) return { event: 'meta' };
        return null;
      }
      if (m.name === 'onLoad') return { event: 'enable' };
      const e = B4_EVENTS[m.name];
      if (e && (e.params || []).length === m.params.length) return e;
      if (/^on[A-Z]/.test(m.name) || m.name === 'getRotations' || m.name === 'getMovementYaw') { if (!this.warnedEvent) this.warnedEvent = {}; if (!this.warnedEvent[m.name]) { this.warnedEvent[m.name] = true; this.warn('Gale 积木没有 ' + m.name + ' 这个事件，它变成了不会被调用的“我的积木”'); } }
      return null;
    },
    blockType(t) {
      if (!t || t === 'void') return 'void';
      if (t === 'boolean' || t === 'Boolean') return 'boolean';
      if (this.isNum(t)) return 'number';
      if (t === 'String' || t === 'char') return 'text';
      return 'any';
    },
    // the method's parameters: event values, or (in my blocks) variables set from the block's arguments
    withParams(m, params, body) {
      this.push();
      this.paramMap = {};
      const prefix = this.prefix; this.prefix = m.name + '.';
      m.params.forEach((p, i) => {
        const spec = params[i];
        if (spec === '$state') { this.paramMap[p.name] = { state: true }; this.declare(p.name, 'PlayerState'); return; }
        if (spec) { this.paramMap[p.name] = spec; this.declare(p.name, spec.type || p.type); return; }
        this.declare(p.name, p.type);
      });
      try { return body(); } finally { this.paramMap = {}; this.pop(); this.prefix = prefix; }
    },
    ownFunction(info) {
      const m = info.m;
      this.inEvent = null; this.inFunction = info;
      const body = [];
      this.push(); this.paramMap = {};
      const prefix = this.prefix; this.prefix = info.blockName + '.';
      const changed = this.assigned(m.body, new Set(info.params.map(p => p.name)));
      info.params.forEach(p => {
        this.declare(p.name, p.java);
        if (changed.has(p.name)) body.push(N('set', { name: this.varName(p.name), value: N('argument', { name: p.name }) }));
        else this.paramMap[p.name] = { arg: true, type: p.java };
      });
      try { body.push(...this.block(m.body)); } finally { this.pop(); this.inFunction = null; this.paramMap = {}; this.prefix = prefix; }
      const result = info.ret === 'number' ? 0 : info.ret === 'boolean' ? false : '';
      this.project.functions.push({ name: info.blockName, parameters: info.params.map(p => ({ name: p.name, type: p.type })), returnType: info.ret, body, result, x: 1300, y: 35 });
    },
    // ===================================================================== statements
    block(st) { if (!st) return []; if (st.k === 'block') { this.push(); try { return st.body.flatMap(s => this.stmt(s)); } finally { this.pop(); } } return this.stmt(st); },
    stmt(s) {
      switch (s.k) {
        case 'empty': return [];
        case 'block': return this.block(s);
        case 'var': return s.decls.flatMap(d => { const v = d.init ? this.value(d.init, d.type) : { node: this.defaultValue(d.type) }; this.declare(d.name, d.type); return [N('set', { name: this.varName(d.name), value: v.node })]; });
        case 'expr': return this.exprStmt(s.e, s);
        case 'if': return [N('if', { condition: this.cond(s.c) }, { body: this.block(s.t), otherwise: s.f ? this.block(s.f) : [] })];
        case 'while': return this.loop(s.c, s.body, [], s);
        case 'do': { const lc = { flag: this.tmp('stop'), used: false }; const first = this.loopSeq(this.listOf_(s.body), lc); const rest = this.loop(s.c, s.body, [], s); return (lc.used ? [N('set', { name: lc.flag, value: false })] : []).concat(first, rest); }
        case 'for': {
          this.push();
          try {
            const out = s.init.flatMap(x => this.stmt(x));
            return out.concat(this.loop(s.c, s.body, s.update, s));
          } finally { this.pop(); }
        }
        case 'foreach': {
          this.push();
          try {
            const list = this.tmp('list'), index = this.tmp('i');
            const iter = this.value(s.iter);
            this.declare(s.name, s.type === 'var' ? null : s.type);
            const item = this.varName(s.name);
            const toList = iter.type && /\[\]$/.test(iter.type) ? iter.node : this.api('util:call', [iter.node, 'toArray'], true);
            const lc = { flag: this.tmp('stop'), used: false };
            const body = [N('set', { name: item, value: this.api('util:call', [N('get', { name: list }), 'get', N('get', { name: index })], true) })]
              .concat(this.loopSeq(this.listOf_(s.body), lc)).concat([N('change', { name: index, value: 1 })]);
            let cond = N('not', { value: N('lt', { a: N('get', { name: index }), b: this.api('util:size', [N('get', { name: list })], true) }) });
            if (lc.used) cond = N('or', { a: N('get', { name: lc.flag }), b: cond });
            return [N('set', { name: list, value: toList }), N('set', { name: index, value: 0 })].concat(lc.used ? [N('set', { name: lc.flag, value: false })] : [], [N('until', { condition: cond }, { body })]);
          } finally { this.pop(); }
        }
        case 'return': return this.returnStmt(s);
        case 'break': return [this.note(s, 'break 不能变成积木，循环会跑完')];
        case 'continue': return [this.note(s, 'continue 不能变成积木')];
        case 'switch': return this.switchStmt(s);
        case 'try': {
          const out = this.block(s.body);
          if (s.catches.some(c => c.body.body.length)) this.warn('try / catch 的 catch 部分没有转换，出错时脚本会停下', s);
          if (s.fin) out.push(...this.block(s.fin));
          return out;
        }
        case 'sync': return this.block(s.body);
        case 'throw': return [this.note(s, 'throw')];
        default: return [this.note(s)];
      }
    },
    loopBody(st, s) { return this.loopSeq(this.listOf_(st), { flag: this.tmp('stop'), used: false }); },
    listOf_(st) { return !st ? [] : st.k === 'block' ? st.body : [st]; },
    // a loop: until (stopped or not condition) { body; updates } — break sets the stop flag, continue skips the rest
    loop(c, bodySt, updates, s) {
      this.push();
      try {
        const lc = { flag: this.tmp('stop'), used: false };
        const body = this.loopSeq(this.listOf_(bodySt), lc).concat(updates.flatMap(u => this.exprStmt(u.e, u)));
        let cond = c ? N('not', { value: this.cond(c) }) : false;
        if (lc.used) cond = cond === false ? N('get', { name: lc.flag }) : N('or', { a: N('get', { name: lc.flag }), b: cond });
        if (!c) this.warn('没有条件的循环（while (true) 之类）在积木里每次事件最多跑 1000 圈', s);
        return (lc.used ? [N('set', { name: lc.flag, value: false })] : []).concat([N('until', { condition: cond }, { body })]);
      } finally { this.pop(); }
    },
    endsJump(st) {
      if (!st) return false;
      if (st.k === 'break' || st.k === 'continue') return true;
      if (st.k === 'block') return st.body.length > 0 && this.endsJump(st.body[st.body.length - 1]);
      if (st.k === 'if') return !!st.f && this.endsJump(st.t) && this.endsJump(st.f);
      return false;
    },
    // the statements of a loop body; an if that ends with break / continue gets the rest of the body as its other branch
    loopSeq(list, lc) {
      const out = [];
      for (let i = 0; i < list.length; i++) {
        const st = list[i];
        if (st.k === 'continue') return out;
        if (st.k === 'break') { lc.used = true; out.push(N('set', { name: lc.flag, value: true })); return out; }
        if (st.k === 'block') { this.push(); try { return out.concat(this.loopSeq(st.body.concat(list.slice(i + 1)), lc)); } finally { this.pop(); } }
        if (st.k === 'if' && (this.endsJump(st.t) || this.endsJump(st.f))) {
          const rest = list.slice(i + 1);
          const tj = this.endsJump(st.t), fj = this.endsJump(st.f);
          const thenList = this.listOf_(st.t), elseList = st.f ? this.listOf_(st.f) : [];
          const cond = this.cond(st.c);
          this.push(); let then; try { then = this.loopSeq(tj ? thenList : thenList.concat(rest), lc); } finally { this.pop(); }
          this.push(); let other; try { other = this.loopSeq(fj ? elseList : elseList.concat(rest), lc); } finally { this.pop(); }
          out.push(N('if', { condition: cond }, { body: then, otherwise: other }));
          return out;
        }
        if (this.containsBreak(st)) this.warn('break / continue 在更深的地方，没法变成积木', st);
        out.push(...this.stmt(st));
      }
      return out;
    },
    containsBreak(st) { if (!st || typeof st !== 'object') return false; if (st.k === 'break' || st.k === 'continue') return true; if (['while', 'do', 'for', 'foreach', 'switch'].includes(st.k)) return false; return Object.values(st).some(v => Array.isArray(v) ? v.some(x => this.containsBreak(x)) : v && typeof v === 'object' && v.k && this.containsBreak(v)); },
    switchStmt(s) {
      const subject = this.value(s.e);
      const tmp = this.tmp('switch');
      const cases = [];
      let pending = [];
      s.cases.forEach(c => {
        pending = pending.concat(c.labels === null ? [null] : c.labels);
        const body = c.body.filter(b => !(b.k === 'break'));
        if (!c.body.length) return;
        cases.push({ labels: pending, body }); pending = [];
      });
      let tail = [];
      for (let i = cases.length - 1; i >= 0; i--) {
        const c = cases[i];
        const body = c.body.flatMap(b => this.stmt(b));
        if (c.labels.includes(null)) { tail = body; continue; }
        const cond = c.labels.map(l => N('eq', { a: N('get', { name: tmp }), b: this.value(l.k === 'name' ? { k: 'lit', v: l.n, type: 'String' } : l).node })).reduce((a, b) => N('or', { a, b }));
        tail = [N('if', { condition: cond }, { body, otherwise: tail })];
      }
      return [N('set', { name: tmp, value: subject.node })].concat(tail);
    },
    returnStmt(s) {
      if (this.inFunction) return [N('return', { value: s.e ? this.value(s.e).node : '' })];
      const ev = this.inEvent || {};
      if (s.e && ev.cancel) {
        const v = this.value(s.e);
        if (v.node === false) return [N('editEvent', { name: 'cancelled', value: true }), N('return', { value: '' })];
        if (v.node === true) return [N('return', { value: '' })];
        return [N('if', { condition: N('not', { value: v.node }) }, { body: [N('editEvent', { name: 'cancelled', value: true })], otherwise: [] }), N('return', { value: '' })];
      }
      if (s.e && this.inEvent && this.inEvent.rotations) return [this.note(s)];
      return [N('return', { value: '' })];
    },
    // an expression used as a statement: assignments, ++ / --, calls
    exprStmt(e, s) {
      if (e.k === 'assign') return this.assign(e);
      if (e.k === 'post' || e.k === 'pre') return this.assign({ k: 'assign', op: e.op === '++' ? '+=' : '-=', t: e.e, v: { k: 'lit', v: 1, type: 'int' }, src: e.src });
      if (e.k === 'call') {
        const r = this.call(e, true);
        if (r.stmts) return r.stmts;
        if (r.node && typeof r.node === 'object' && r.node.op && r.statement) return [r.node];
        if (r.node && typeof r.node === 'object' && /^api:/.test(r.node.op)) { const op = 'do:' + r.node.op.slice(4); if (this.has(op)) return [Object.assign({}, r.node, { op })]; return [N('set', { name: '__ignored', value: r.node })]; }
        if (r.node && typeof r.node === 'object' && /^result:/.test(r.node.op)) return [Object.assign({}, r.node, { op: 'custom:' + r.node.op.slice(7) })];
        if (r.node && typeof r.node === 'object' && r.node.op === 'note') return [r.node];
        return r.node !== undefined && typeof r.node === 'object' ? [N('set', { name: '__ignored', value: r.node })] : [];
      }
      if (e.k === 'new') { const v = this.value(e); return v.node && typeof v.node === 'object' ? [N('set', { name: '__ignored', value: v.node })] : []; }
      return [this.note(s || e)];
    },
    assign(e) {
      if (e.op === '=' && e.v.k === 'assign' && e.v.op === '=') { const inner = this.assign(e.v); return inner.concat(this.assign({ k: 'assign', op: '=', t: e.t, v: e.v.t, src: e.src })); }
      const t = e.t;
      let value;
      if (e.op === '=') value = this.value(e.v, this.typeOf(t));
      else value = this.binop(e.op.slice(0, -1), this.value(t), this.value(e.v), e);
      const v = value.node;
      if (t.k === 'name') {
        const p = this.paramMap && this.paramMap[t.n];
        if (p && p.op === 'event') return [N('editEvent', { name: p.name, value: v })];
        if (p && p.arg) return [this.note(e, '给参数赋值')];
        const target = this.varName(t.n);
        if (e.op === '+=' && this.isNum(this.typeOf(t)) && this.isNum(value.type) && !this.isInt(this.typeOf(t))) return [N('change', { name: target, value: this.value(e.v).node })];
        return [N('set', { name: target, value: v })];
      }
      if (t.k === 'field') {
        const o = this.objectOf(t.obj);
        if (o.state) return [N('editEvent', { name: PLAYER_STATE[t.n] || t.n, value: v })];
        if (t.obj.k === 'this') return [N('set', { name: t.n, value: v })];
        return [this.api('util:setField', [o.node, t.n, v], false)];
      }
      if (t.k === 'index') return [this.api('util:call', [this.value(t.arr).node, 'set', this.value(t.i).node, v], false)];
      return [this.note(e)];
    },
    // ===================================================================== expressions: {node, type}
    cond(e) { return this.value(e).node; },
    typeOf(e) { try { return this.value(e).type; } catch (err) { return null; } },
    value(e, want) {
      const r = this.expr(e, want);
      return r;
    },
    expr(e, want) {
      switch (e.k) {
        case 'lit': {
          if (e.type === 'null') return { node: '', type: 'null' };
          if (e.type === 'char') return { node: e.v, type: 'String' };
          return { node: lit(e.v), type: e.type };
        }
        case 'name': return this.nameValue(e);
        case 'this': return { node: '', type: 'this' };
        case 'field': return this.fieldValue(e);
        case 'call': return this.call(e, false);
        case 'index': return { node: this.api('util:call', [this.value(e.arr).node, 'get', this.value(e.i).node], true), type: (this.typeOf(e.arr) || '').replace(/\[\]$/, '') || null };
        case 'new': return this.newValue(e);
        case 'newArray': {
          if (e.init) return this.expr(e.init, e.type);
          const base = e.type.replace(/\[\]/g, '');
          return { node: this.api('util:newArray', [this.value(e.dims[0]).node, this.defaultValue(base)], true), type: e.type };
        }
        case 'arrayInit': {
          const items = e.items.map(x => this.value(x).node);
          return { node: this.listOf(items, e), type: want || 'Object[]' };
        }
        case 'unary': {
          const v = this.value(e.e);
          if (e.op === '-') return typeof v.node === 'number' ? { node: -v.node, type: v.type } : { node: N('math', { fn: 'neg', a: v.node, b: 0 }), type: v.type };
          if (e.op === '+') return v;
          if (e.op === '!') return { node: N('not', { value: v.node }), type: 'boolean' };
          if (e.op === '~') return { node: N('math', { fn: 'not', a: v.node, b: 0 }), type: 'int' };
          break;
        }
        case 'bin': return this.binop(e.op, this.value(e.l), this.value(e.r), e);
        case 'cond': { const a = this.value(e.a), b = this.value(e.b); return { node: N('choose', { condition: this.cond(e.c), a: a.node, b: b.node }), type: a.type || b.type }; }
        case 'cast': {
          const v = this.value(e.e);
          if (['int', 'short', 'byte', 'char'].includes(e.type) && this.isNum(v.type) && !this.isInt(v.type)) return { node: N('math', { fn: 'int', a: v.node, b: 0 }), type: 'int' };
          if (e.type === 'long' && this.isNum(v.type) && !this.isInt(v.type)) return { node: N('math', { fn: 'long', a: v.node, b: 0 }), type: 'long' };
          return { node: v.node, type: e.type };
        }
        case 'inst': return { node: this.api('util:instanceOf', [this.value(e.e).node, e.type.replace(/<.*$/, '')], true), type: 'boolean' };
        case 'assign': return { node: this.note(e, '表达式里的赋值不能变成积木'), type: null };
        case 'post': case 'pre': return { node: this.note(e, '表达式里的 ++ / -- 不能变成积木'), type: 'int' };
        case 'lambda': return { node: this.note(e, 'lambda / 方法引用不能变成积木'), type: null };
        case 'classLit': return { node: this.note(e), type: null };
      }
      return { node: this.note(e), type: null };
    },
    listOf(items, e) {
      const def = this.defs['api:util:newList'];
      const max = def ? def.fields.length : 12;
      if (items.length > max) this.warn('数组超过 ' + max + ' 项，只转换了前 ' + max + ' 项', e);
      return this.api('util:newList', items.slice(0, max), true);
    },
    api(key, args, reporter) {
      const op = (reporter ? 'api:' : 'do:') + key;
      const a = {}; args.forEach((v, i) => { a['a' + i] = v === undefined || v === null ? '' : v; });
      return N(op, a);
    },
    nameValue(e) {
      const p = this.paramMap && this.paramMap[e.n];
      if (p) {
        if (p.state) return { node: '', type: 'PlayerState', state: true };
        if (p.op === 'event') return { node: N('event', { name: p.name }), type: p.type };
        if (p.api) return { node: this.api(p.api, [], true), type: p.type };
        if ('lit' in p) return { node: p.lit, type: p.type };
        if (p.arg) return { node: N('argument', { name: e.n }), type: p.type };
      }
      const t = this.lookup(e.n);
      if (t !== undefined) return { node: N('get', { name: this.varName(e.n) }), type: t };
      if (B4_NAMESPACES.has(e.n)) return { node: '', type: '$ns', ns: e.n };
      if (/^[A-Z]/.test(e.n)) return { node: '', type: '$class', cls: e.n };
      this.warn('不认识的名字 ' + e.n + '，当作变量', e);
      return { node: N('get', { name: e.n }), type: null };
    },
    objectOf(e) {
      if (e.k === 'name') { const v = this.nameValue(e); return v; }
      return this.value(e);
    },
    fieldValue(e) {
      if (e.obj.k === 'this') return this.nameValue({ k: 'name', n: e.n, src: e.src });
      if (e.obj.k === 'name' && e.obj.n === 'Math' && (e.n === 'PI' || e.n === 'E')) return { node: Math[e.n], type: 'double' };
      if (e.obj.k === 'name' && /^(Integer|Long|Short|Byte|Float|Double)$/.test(e.obj.n) && /^(MAX_VALUE|MIN_VALUE)$/.test(e.n)) {
        const L = { Integer: [2147483647, -2147483648], Long: [9223372036854775807, -9223372036854775808], Short: [32767, -32768], Byte: [127, -128], Float: [3.4028235e38, 1.4e-45], Double: [Number.MAX_VALUE, Number.MIN_VALUE] }[e.obj.n];
        return { node: e.n === 'MAX_VALUE' ? L[0] : L[1], type: e.obj.n === 'Float' || e.obj.n === 'Double' ? 'double' : 'int' };
      }
      const o = this.objectOf(e.obj);
      if (o.state) return { node: N('event', { name: PLAYER_STATE[e.n] || e.n }), type: PLAYER_STATE_TYPES[e.n] || null };
      if (o.type === '$ns' || o.type === '$class') {
        const f = this.fieldsOf[(o.ns || o.cls) + '.' + e.n];
        if (f) return { node: this.api(f.key, [], true), type: f.returns };
        return { node: this.note(e), type: null };
      }
      if (e.n === 'length' && o.type && (/\[\]$/.test(o.type) || o.type === 'List')) return { node: this.api('util:size', [o.node], true), type: 'int' };
      for (const c of this.lineage(o.type)) {
        const f = this.fieldsOf[c + '.' + e.n];
        if (f) return { node: this.api(f.key, [o.node], true), type: f.returns };
      }
      return { node: this.api('util:getField', [o.node, e.n], true), type: null };
    },
    newValue(e) {
      const t = e.type;
      if (e.body) return { node: this.note(e, '匿名类不能变成积木'), type: t };
      if (/^(ArrayList|LinkedList|List|Vector|CopyOnWriteArrayList)$/.test(t)) return { node: this.api('util:newList', [], true), type: 'List' };
      if (/^(HashMap|LinkedHashMap|TreeMap|Map|ConcurrentHashMap|HashSet|LinkedHashSet|TreeSet)$/.test(t)) {
        if (/Set$/.test(t)) return { node: this.api('util:newList', [], true), type: 'List' };
        return { node: this.api('util:newMap', [], true), type: 'Map' };
      }
      if (t === 'Random') return { node: '', type: 'Random' };
      if (t === 'String') return { node: e.args.length ? N('join', { a: '', b: this.value(e.args[0]).node }) : '', type: 'String' };
      if (t === 'StringBuilder' || t === 'StringBuffer') return { node: e.args.length ? N('join', { a: '', b: this.value(e.args[0]).node }) : '', type: 'String' };
      if (/^(Integer|Double|Float|Long)$/.test(t) && e.args.length === 1) return { node: N('add', { a: this.value(e.args[0]).node, b: 0 }), type: t };
      const args = e.args.map(a => this.value(a));
      const c = this.pick(this.ctors[t], args, args.map(a => a.type));
      if (c) return { node: this.api(c.key, args.map(a => a.node), true), type: t };
      return { node: this.note(e, '不认识的 new ' + t), type: t };
    },
    // ---- calls
    call(e, statement) {
      const args = () => e.args.map(a => this.value(a));
      if (!e.obj || e.obj.k === 'this') return this.unqualified(e, args, statement);
      const o = this.objectOf(e.obj);
      // B4 static API (client.jump(), modules.getButton(...) ...)
      if (o.type === '$ns') return this.b4Static(o.ns, e, args(), statement);
      if (o.type === '$class') return this.javaStatic(o.cls, e, args, statement);
      const a = args();
      const t = o.type;
      if (t === 'Random') return this.randomCall(e, a);
      if (t === 'String' || t === 'char' || (!t && ['equals', 'equalsIgnoreCase', 'startsWith', 'endsWith', 'contains', 'toLowerCase', 'toUpperCase', 'trim', 'isEmpty', 'length', 'charAt', 'substring', 'indexOf', 'split', 'replace'].includes(e.n) && e.obj.k === 'lit')) {
        if (e.n === 'equals' && a.length === 1) return { node: N('eq', { a: o.node, b: a[0].node }), type: 'boolean' };
        if (e.n === 'contains' && a.length === 1) return { node: N('contains', { a: o.node, b: a[0].node }), type: 'boolean' };
        if (e.n === 'length' && a.length === 0) return { node: this.api('util:size', [o.node], true), type: 'int' };
        if (e.n === 'toString' && a.length === 0) return { node: o.node, type: 'String' };
      }
      if (e.n === 'equals' && a.length === 1) return { node: N('eq', { a: o.node, b: a[0].node }), type: 'boolean' };
      if (StringBuilderLike(t) && e.n === 'append') return { node: N('plus', { a: o.node, b: a[0] ? a[0].node : '' }), type: 'String', reassign: e.obj };
      // methods of B4 objects (Entity.getHealth() ...), through the class and its parents
      for (const c of this.lineage(t)) {
        const m = this.pick(this.methods[c + '.' + e.n], a, a.map(x => x.type));
        if (m) return { node: this.api(m.key, [o.node].concat(a.map(x => x.node)), true), type: m.returns };
      }
      // anything else: called by name on whatever the value is when the script runs
      if (a.length > 3) return { node: this.note(e, '方法参数超过 3 个'), type: null };
      return { node: this.api('util:call', [o.node, e.n].concat(a.map(x => x.node)), true), type: t === 'List' && e.n === 'get' ? null : stringReturn(e.n) };
    },
    randomCall(e, a) {
      const r = N('math', { fn: 'random', a: 0, b: 0 });
      switch (e.n) {
        case 'nextInt': return a.length ? { node: N('math', { fn: 'floor', a: N('mul', { a: r, b: a[0].node }), b: 0 }), type: 'int' } : { node: N('math', { fn: 'int', a: N('sub', { a: N('mul', { a: r, b: 4294967296 }), b: 2147483648 }), b: 0 }), type: 'int' };
        case 'nextDouble': case 'nextFloat': return { node: r, type: 'double' };
        case 'nextBoolean': return { node: N('lt', { a: r, b: 0.5 }), type: 'boolean' };
        case 'nextLong': return { node: N('math', { fn: 'floor', a: N('mul', { a: r, b: 9007199254740991 }), b: 0 }), type: 'long' };
        default: return { node: this.note(e, 'Random.' + e.n), type: 'double' };
      }
    },
    javaStatic(cls, e, args, statement) {
      const a = args();
      if (cls === 'Math' || cls === 'StrictMath') {
        if (MATH[e.n] !== undefined) return { node: N('math', { fn: e.n, a: a[0] ? a[0].node : 0, b: a[1] ? a[1].node : 0 }), type: e.n === 'round' ? 'long' : 'double' };
        if (e.n === 'floorMod') return { node: N('math', { fn: 'imod', a: N('add', { a: N('math', { fn: 'imod', a: a[0].node, b: a[1].node }), b: a[1].node }), b: a[1].node }), type: 'int' };
        if (e.n === 'floorDiv') return { node: N('math', { fn: 'floor', a: N('div', { a: a[0].node, b: a[1].node }), b: 0 }), type: 'int' };
      }
      if (cls === 'Integer' || cls === 'Long') {
        if (e.n === 'rotateLeft') return { node: N('math', { fn: 'rotl', a: a[0].node, b: a[1].node }), type: 'int' };
        if (e.n === 'rotateRight') return { node: N('math', { fn: 'rotr', a: a[0].node, b: a[1].node }), type: 'int' };
        if (e.n === 'parseInt' || e.n === 'valueOf' || e.n === 'parseLong') return { node: N('math', { fn: 'int', a: N('add', { a: a[0].node, b: 0 }), b: 0 }), type: 'int' };
        if (e.n === 'toString') return { node: N('join', { a: '', b: a[0].node }), type: 'String' };
        if (e.n === 'max' || e.n === 'min' || e.n === 'abs' || e.n === 'signum') return { node: N('math', { fn: e.n, a: a[0].node, b: a[1] ? a[1].node : 0 }), type: 'int' };
      }
      if ((cls === 'Double' || cls === 'Float') && (e.n === 'parseDouble' || e.n === 'parseFloat' || e.n === 'valueOf')) return { node: N('add', { a: a[0].node, b: 0 }), type: 'double' };
      if ((cls === 'Double' || cls === 'Float') && e.n === 'isNaN') return { node: N('not', { value: N('eq', { a: a[0].node, b: a[0].node }) }), type: 'boolean' };
      if (cls === 'String' && e.n === 'valueOf') return { node: N('join', { a: '', b: a[0].node }), type: 'String' };
      if (cls === 'Boolean' && e.n === 'parseBoolean') return { node: N('eq', { a: a[0].node, b: 'true' }), type: 'boolean' };
      if (cls === 'System' && e.n === 'currentTimeMillis') return { node: this.api('util:time', [], true), type: 'long' };
      if (cls === 'System' && e.n === 'nanoTime') return { node: this.api('util:nanoTime', [], true), type: 'long' };
      if (cls === 'Arrays' && e.n === 'asList') return { node: this.listOf(a.map(x => x.node), e), type: 'List' };
      if (cls === 'Collections' && e.n === 'emptyList') return { node: this.api('util:newList', [], true), type: 'List' };
      if (cls === 'Collections' && /^(synchronized|unmodifiable)/.test(e.n) && a.length === 1) return a[0];
      if (cls === 'Thread' && e.n === 'sleep') return { node: this.note(e, '积木不能暂停（Thread.sleep）'), type: null };
      if (cls === 'MathHelper' || cls === 'Mth') {
        if (e.n === 'wrapAngleTo180_float' || e.n === 'wrapAngleTo180_double') { this.warn('MathHelper.' + e.n + ' 用“取余”近似', e); return { node: N('sub', { a: N('mod', { a: N('add', { a: N('mod', { a: N('add', { a: a[0].node, b: 180 }), b: 360 }), b: 360 }), b: 360 }), b: 180 }), type: 'double' }; }
      }
      return { node: this.note(e, '不认识的 ' + cls + '.' + e.n), type: null };
    },
    b4Static(ns, e, a, statement) {
      // B4 settings: modules.getButton / getSlider(getScriptName(), name) read this script's own settings
      if (ns === 'modules' && (e.n === 'getButton' || e.n === 'getSlider') && a.length === 2 && this.isOwnScript(e.args[0])) return { node: N('b4setting', { name: a[1].node }), type: e.n === 'getButton' ? 'boolean' : 'double' };
      if (ns === 'modules' && /^register/.test(e.n)) { this.warn('模块参数要在 onLoad 里用常量注册才能变成脚本参数', e); return { node: this.note(e), type: null }; }
      const m = this.pick(this.static[ns + '.' + e.n], a, a.map(x => x.type));
      if (!m) return { node: this.note(e, 'B4 没有 ' + ns + '.' + e.n + '（' + a.length + ' 个参数）'), type: null };
      return { node: this.api(m.key, a.map(x => x.node), true), type: m.returns };
    },
    isOwnScript(arg) {
      if (arg.k === 'call' && !arg.obj && arg.n === 'getScriptName') return true;
      return arg.k === 'lit' && arg.v === this.name;
    },
    unqualified(e, args, statement) {
      if (e.n === 'getScriptName' && !e.args.length) return { node: this.name, type: 'String' };
      // the script's own methods → my blocks
      const info = this.own[e.n + '/' + e.args.length];
      if (info) {
        const a = args(); const values = {};
        info.params.forEach((p, i) => { values[p.name] = a[i] ? a[i].node : ''; });
        return info.ret === 'void' ? { node: N('custom:' + info.blockName, values), statement: true, type: 'void' } : { node: N('result:' + info.blockName, values), type: info.m.ret };
      }
      if (this.kind === 'gale') { const g = this.galeApi(e, args); if (g) return g; }
      return { node: this.note(e, '不认识的方法 ' + e.n), type: null };
    },
    // ---- Gale scripts: GaleScript's own methods
    galeApi(e, args) {
      const a = args(); const s = i => e.args[i] && e.args[i].k === 'lit' ? e.args[i].v : undefined;
      const v = i => a[i] ? a[i].node : '';
      switch (e.n) {
        case 'print': return { node: N('print', { text: v(0) }), statement: true };
        case 'hud': return { node: N('hud', { text: v(0), x: v(1), y: v(2), color: v(3) }), statement: true };
        case 'sprint': return { node: N('sprint', { value: v(0) }), statement: true };
        case 'module': return { node: N('module', { name: v(0), value: v(1) }), statement: true };
        case 'sense': if (s(0) !== undefined) return { node: N('sense', { name: s(0) }), type: null }; break;
        case 'setting': if (s(0) !== undefined) return { node: N('setting:' + s(0), {}), type: null }; return { node: N('b4setting', { name: v(0) }), type: null };
        case 'event': if (s(0) !== undefined) return { node: N('event', { name: s(0) }), type: null }; break;
        case 'editEvent': if (s(0) !== undefined) return { node: N('editEvent', { name: s(0), value: v(1) }), statement: true }; break;
        case 'get': if (s(0) !== undefined) return { node: N('get', { name: s(0) }), type: null }; break;
        case 'set': if (s(0) !== undefined) return { node: N('set', { name: s(0), value: v(1) }), statement: true }; break;
        case 'change': if (s(0) !== undefined) return { node: N('change', { name: s(0), value: v(1) }), statement: true }; break;
        case 'listAdd': if (s(0) !== undefined) return { node: N('listAdd', { name: s(0), value: v(1) }), statement: true }; break;
        case 'listClear': if (s(0) !== undefined) return { node: N('listClear', { name: s(0) }), statement: true }; break;
        case 'listItem': if (s(0) !== undefined) return { node: N('listItem', { name: s(0), index: v(1) }), type: null }; break;
        case 'listSize': if (s(0) !== undefined) return { node: N('listSize', { name: s(0) }), type: 'int' }; break;
        case 'text': return { node: N('join', { a: '', b: v(0) }), type: 'String' };
        case 'number': return { node: N('add', { a: v(0), b: 0 }), type: 'double' };
        case 'truth': return { node: N('and', { a: v(0), b: true }), type: 'boolean' };
        case 'op': if (s(0) !== undefined) return { node: N(s(0), { a: v(1), b: v(2) }), type: null }; break;
        case 'math': if (s(0) !== undefined) return { node: N('math', { fn: s(0), a: v(1), b: v(2) }), type: 'double' }; break;
        case 'b4setting': return { node: N('b4setting', { name: v(0) }), type: null };
        case 'draw': if (s(0) !== undefined && GALE_DRAW[s(0)]) { const args2 = {}; GALE_DRAW[s(0)].forEach((f, i) => { args2[f] = v(i + 1); }); return { node: N(s(0), args2), statement: true }; } break;
        case 'api': if (s(0) !== undefined) return { node: this.api(s(0), a.slice(1).map(x => x.node), true), type: null }; break;
        case 'step': return { stmts: [] };
      }
      return null;
    },
    galeMeta(methods) {
      methods.forEach(m => {
        const ret = m.body && m.body.body.find(s => s.k === 'return');
        if (!ret || !ret.e) return;
        if (m.name === 'category' && ret.e.k === 'lit') this.project.category = String(ret.e.v);
        if (m.name === 'description' && ret.e.k === 'lit') this.project.description = String(ret.e.v);
        if (m.name === 'settings') {
          const call = ret.e;
          const list = call.k === 'call' && (call.n === 'asList' || call.n === 'of') ? call.args : [];
          list.forEach(c => {
            if (c.k !== 'call') return;
            const vals = c.args.map(x => this.constValue(x));
            if (vals.some(x => x === undefined)) { this.warn('参数的定义不是常量，没有转换', c); return; }
            if (c.n === 'toggle') this.addSetting({ name: vals[0], type: 'boolean', value: !!vals[1] });
            else if (c.n === 'number') this.addSetting({ name: vals[0], type: 'number', value: vals[1], min: vals[2], max: vals[3], step: vals[4] });
            else if (c.n === 'text') this.addSetting({ name: vals[0], type: 'text', value: String(vals[1]) });
            else if (c.n === 'color') this.addSetting({ name: vals[0], type: 'color', value: String(vals[1]) });
            else if (c.n === 'choice') this.addSetting({ name: vals[0], type: 'choice', value: vals[1], options: vals.slice(2).flat() });
          });
        }
      });
    },
    galeOnEvent(m, add) {
      const sw = m.body.body.find(s => s.k === 'switch');
      if (!sw) { this.warn('onEvent 里没有 switch，没有转换', m); return; }
      this.withParams(m, [], () => {
        sw.cases.forEach(c => {
          (c.labels || []).forEach(l => {
            if (l.k !== 'lit') return;
            const body = c.body.filter(b => b.k !== 'break').flatMap(b => this.stmt(b));
            add(String(l.v), body);
          });
        });
        return [];
      });
    },
    // ---- B4 onLoad: modules.register* become script settings, the rest runs when the script turns on
    onLoad(block) {
      const out = [];
      this.localInits = {};
      (block.body || []).forEach(s => { if (s.k === 'var') s.decls.forEach(d => { if (d.init) this.localInits[d.name] = d.init; }); });
      (block.body || []).forEach(s => {
        const e = s.k === 'expr' ? s.e : null;
        if (e && e.k === 'call' && e.obj && e.obj.k === 'name' && e.obj.n === 'modules' && /^register/.test(e.n)) { this.register(e); return; }
        out.push(...this.stmt(s));
      });
      return out;
    },
    constValue(e) {
      if (!e) return undefined;
      if (e.k === 'lit') return e.type === 'null' ? '' : e.v;
      if (e.k === 'unary' && e.op === '-') { const v = this.constValue(e.e); return typeof v === 'number' ? -v : undefined; }
      if (e.k === 'bin' && e.op === '+') { const a = this.constValue(e.l), b = this.constValue(e.r); if (a === undefined || b === undefined) return undefined; return typeof a === 'number' && typeof b === 'number' ? a + b : String(a) + String(b); }
      if (e.k === 'cast') return this.constValue(e.e);
      if (e.k === 'name' && this.localInits && this.localInits[e.n]) return this.constValue(this.localInits[e.n]);
      if (e.k === 'name' && this.fieldInits[e.n] !== undefined && this.fieldInits[e.n] !== null) return this.constValue(this.fieldInits[e.n]);
      if (e.k === 'arrayInit' || (e.k === 'newArray' && e.init)) { const items = (e.init || e).items.map(x => this.constValue(x)); return items.some(x => x === undefined) ? undefined : items; }
      return undefined;
    },
    register(e) {
      const v = e.args.map(a => this.constValue(a));
      if (v.some(x => x === undefined)) { this.warn('注册参数用的不是常量，没有变成脚本参数', e); return; }
      if (e.n === 'registerDescription') { this.project.description = String(v[0]).slice(0, 200); return; }
      if (e.n === 'registerButton') { this.addSetting({ name: v[0], type: 'boolean', value: !!v[1] }); return; }
      if (e.n === 'registerSlider') {
        if (Array.isArray(v[3])) { const options = v[3].map(String); this.addSetting({ name: v[0], type: 'choice', value: options[Math.max(0, Math.min(options.length - 1, Math.round(v[2])))], options }); return; }
        const value = Number(v[2]), min = Number(v[3]), max = Number(v[4]); let step = Number(v[5]); if (!(step > 0)) step = 1;
        this.addSetting({ name: v[0], type: 'number', value: Math.min(max, Math.max(min, value)), min, max, step }); return;
      }
      this.warn('不支持的 modules.' + e.n, e);
    },
    addSetting(s) {
      if (!s.name || this.project.settings.some(x => x.name.replace(/ /g, '').toLowerCase() === String(s.name).replace(/ /g, '').toLowerCase())) return;
      s.name = String(s.name).slice(0, 64);
      if (s.type === 'number' && !(s.min <= s.value && s.value <= s.max)) { s.min = Math.min(s.min, s.value); s.max = Math.max(s.max, s.value); }
      if (s.type === 'choice' && (!s.options || !s.options.length)) return;
      if (s.type === 'color' && !/^#([\da-f]{6}|[\da-f]{8})$/i.test(s.value)) s.type = 'text';
      this.project.settings.push(s);
    },
    // ---- operators
    binop(op, l, r, e) {
      const lt = l.type, rt = r.type, a = l.node, b = r.node;
      const ints = this.isInt(lt) && this.isInt(rt), nums = this.isNum(lt) && this.isNum(rt);
      switch (op) {
        case '+':
          if (lt === 'String' || rt === 'String') return { node: N('join', { a, b }), type: 'String' };
          if (ints) return { node: N('math', { fn: 'iadd', a, b }), type: 'int' };
          if (nums) return { node: N('add', { a, b }), type: 'double' };
          return { node: N('plus', { a, b }), type: null };
        case '-': return ints ? { node: N('math', { fn: 'isub', a, b }), type: 'int' } : { node: N('sub', { a, b }), type: 'double' };
        case '*': return ints ? { node: N('math', { fn: 'imul', a, b }), type: 'int' } : { node: N('mul', { a, b }), type: 'double' };
        case '/': return ints ? { node: N('math', { fn: 'idiv', a, b }), type: 'int' } : { node: N('div', { a, b }), type: 'double' };
        case '%': return ints ? { node: N('math', { fn: 'imod', a, b }), type: 'int' } : { node: N('mod', { a, b }), type: 'double' };
        case '<': return { node: N('lt', { a, b }), type: 'boolean' };
        case '>': return { node: N('gt', { a, b }), type: 'boolean' };
        case '<=': return { node: N('not', { value: N('gt', { a, b }) }), type: 'boolean' };
        case '>=': return { node: N('not', { value: N('lt', { a, b }) }), type: 'boolean' };
        case '==': case '!=': {
          let node;
          if (lt === 'null') node = this.api('util:isNull', [b], true);
          else if (rt === 'null') node = this.api('util:isNull', [a], true);
          else node = N('eq', { a, b });
          return { node: op === '==' ? node : N('not', { value: node }), type: 'boolean' };
        }
        case '&&': return { node: N('and', { a, b }), type: 'boolean' };
        case '||': return { node: N('or', { a, b }), type: 'boolean' };
        case '&': return lt === 'boolean' || rt === 'boolean' ? { node: N('and', { a, b }), type: 'boolean' } : { node: N('math', { fn: 'and', a, b }), type: 'int' };
        case '|': return lt === 'boolean' || rt === 'boolean' ? { node: N('or', { a, b }), type: 'boolean' } : { node: N('math', { fn: 'or', a, b }), type: 'int' };
        case '^': return lt === 'boolean' || rt === 'boolean' ? { node: N('not', { value: N('eq', { a, b }) }), type: 'boolean' } : { node: N('math', { fn: 'xor', a, b }), type: 'int' };
        case '<<': return { node: N('math', { fn: 'shl', a, b }), type: 'int' };
        case '>>': return { node: N('math', { fn: 'shr', a, b }), type: 'int' };
        case '>>>': return { node: N('math', { fn: 'ushr', a, b }), type: 'int' };
      }
      return { node: this.note(e), type: null };
    }
  };
  function StringBuilderLike(t) { return t === 'StringBuilder' || t === 'StringBuffer'; }
  function stringReturn(n) { return ['toString', 'toLowerCase', 'toUpperCase', 'trim', 'substring', 'replace', 'getName', 'name'].includes(n) ? 'String' : ['size', 'length', 'indexOf'].includes(n) ? 'int' : ['isEmpty', 'contains', 'startsWith', 'endsWith', 'equalsIgnoreCase', 'containsKey'].includes(n) ? 'boolean' : null; }

  // ===================================================================== entry point
  function convert(source, name, catalog, defs) {
    const c = new Converter(String(source).replace(/\r\n/g, '\n'), name, catalog || {}, defs);
    const result = c.convert();
    // values the editor shows as literals need simple types (a few converted numbers can be -0 or NaN)
    const fix = v => { if (typeof v === 'number' && !Number.isFinite(v)) return 0; return v; };
    // every input the block has gets a value (the editor's blocks have them all; empty extra arguments are dropped when it runs)
    (function fill(x) {
      if (Array.isArray(x)) { x.forEach(fill); return; }
      if (!x || typeof x !== 'object') return;
      const d = x.op && defs && defs[x.op];
      if (d && d.fields && x.args) d.fields.forEach(f => { if (!(f[0] in x.args)) x.args[f[0]] = f[3] === undefined || f[3] === null ? '' : JSON.parse(JSON.stringify(f[3])); });
      Object.keys(x).forEach(k => fill(x[k]));
    })(result.project);
    (function values(x) {
      if (Array.isArray(x)) { x.forEach(values); return; }
      if (!x || typeof x !== 'object') return;
      if (x.args) Object.keys(x.args).forEach(k => { const v = x.args[k]; if (v && typeof v === 'object' && v.op === 'note') v.op = 'noteValue'; });
      if (x.result && typeof x.result === 'object' && x.result.op === 'note') x.result.op = 'noteValue';
      Object.keys(x).forEach(k => values(x[k]));
    })(result.project);
    (function clean(x) { if (Array.isArray(x)) x.forEach((v, i) => { x[i] = fix(v); clean(v); }); else if (x && typeof x === 'object') Object.keys(x).forEach(k => { x[k] = fix(x[k]); clean(x[k]); }); })(result.project);
    return result;
  }
  root.GaleConvert = { convert, tokenize, Parser };
}(typeof window !== 'undefined' ? window : globalThis));
