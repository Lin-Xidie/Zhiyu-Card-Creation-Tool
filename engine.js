/* 织语预览引擎：按 1.6.1.wgt 的显示层行为还原
 * applyAgentRegexRules（HTML 岛用 <!--zy-regex-html-open/close--> 包住，后续规则仍可匹配岛内文本）
 * -> extractAgentRegexHtmlIslands -> marked(breaks/gfm) -> restore -> onclick/交互 -> sanitize
 */
(function (global) {
  'use strict';

  var OPEN = '<!--zy-regex-html-open-->';
  var CLOSE = '<!--zy-regex-html-close-->';
  var PH_OPEN = '\uE100';
  var PH_CLOSE = '\uE101';
  var PH_RE = /\uE100(\d+)\uE101/g;

  function str(v) { return v == null ? '' : String(v); }

  function isRuleDisabled(rule) {
    if (!rule) return true;
    if (rule.enabled === false) return true;
    var d = rule.disabled;
    return d === 1 || d === true || d === '1' || d === 'true';
  }

  function compile(src) {
    if (src == null || !str(src).trim()) return null;
    try { return new RegExp(str(src), 'g'); } catch (e) { return null; }
  }

  function applyCaptures(content, groups) {
    return str(content).replace(/\$(\d+)/g, function (m, d) {
      var i = parseInt(d, 10);
      if (i < 1 || i >= groups.length) return m;
      return str(groups[i]).replace(/\r\n|\r|\n/g, '<br/>');
    });
  }

  function looksHtml(s) { return /<[a-zA-Z!/][^<>]*>/.test(str(s)); }

  function applyRules(text, rules) {
    var out = str(text);
    if (!Array.isArray(rules)) return out;
    for (var i = 0; i < rules.length; i++) {
      var rule = rules[i];
      if (isRuleDisabled(rule)) continue;
      var re = compile(rule.regex);
      if (!re) continue;
      var content = str(rule.content);
      var html = looksHtml(content);
      out = out.replace(re, function () {
        var groups = Array.prototype.slice.call(arguments, 0, -2);
        var rep = applyCaptures(content, groups);
        return html ? OPEN + rep + CLOSE : rep;
      });
    }
    return out;
  }

  function stripMarks(s) {
    return str(s).split(OPEN).join('').split(CLOSE).join('');
  }

  function findClose(s, from) {
    var depth = 1;
    var i = from;
    while (i < s.length) {
      var o = s.indexOf(OPEN, i);
      var c = s.indexOf(CLOSE, i);
      if (c < 0) return -1;
      if (o >= 0 && o < c) { depth++; i = o + OPEN.length; }
      else {
        depth--;
        if (depth === 0) return c;
        i = c + CLOSE.length;
      }
    }
    return -1;
  }

  function extractIslands(text) {
    var s = str(text);
    var islands = [];
    var out = '';
    var i = 0;
    while (i < s.length) {
      var o = s.indexOf(OPEN, i);
      if (o < 0) { out += s.slice(i); break; }
      out += s.slice(i, o);
      var c = findClose(s, o + OPEN.length);
      if (c < 0) {
        out += stripMarks(s.slice(o));
        break;
      }
      var inner = stripMarks(s.slice(o + OPEN.length, c));
      out += PH_OPEN + islands.length + PH_CLOSE;
      islands.push(inner);
      i = c + CLOSE.length;
    }
    return { html: out, islands: islands };
  }

  function escapeHtml(s) {
    return str(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  }

  function markdownToHtml(source, islands) {
    var s = escapeHtml(source);
    s = s.replace(/\*\*([\s\S]+?)\*\*/g, '<b>$1</b>');
    s = s.replace(/`([^`\n]+)`/g, '<code>$1</code>');
    s = s.replace(/!\[([^\]\n]*)\]\((https?:\/\/[^)\s]+|data:image\/[^)\s]+)\)/g, function (m, alt, u) {
      return '<img class="zy-img" src="' + u.replace(/"/g, '&quot;') + '" alt="' + alt + '" loading="lazy" referrerpolicy="no-referrer">';
    });
    s = s.replace(/\[([^\]\n]+)\]\(([^)\s]+)\)/g, function (m, t, u) {
      if (/^\s*javascript:/i.test(u)) return m;
      var media = mediaTag(u, t);
      if (media) return media;
      return '<a href="' + u.replace(/"/g, '&quot;') + '" target="_blank" rel="noreferrer">' + t + '</a>';
    });
    // 直接贴的图片 / 音频 / 视频直链（独占一行、或「说明：链接」都认）
    s = s.replace(/(https?:\/\/[^\s<）)。，]+?\.(?:png|jpe?g|gif|webp|avif|bmp|mp3|wav|ogg|m4a|aac|flac|opus|mp4|webm))/gi,
      function (url, _ext, offset, whole) {
        var before = whole.slice(Math.max(0, offset - 6), offset);
        if (before.slice(-2) === '](' || before.indexOf('src=') >= 0) return url;
        var media = mediaTag(url, '');
        return media || url;
      });
    s = s.replace(/\r\n|\r/g, '\n');
    var paras = s.split(/\n{2,}/);
    var html = paras.map(function (p) {
      if (!p.trim()) return '';
      return '<p>' + p.replace(/\n/g, '<br>') + '</p>';
    }).join('');
    return html.replace(PH_RE, function (m, idx) {
      return islands[parseInt(idx, 10)] || '';
    });
  }

  var ALLOWED_CLICK = /^\s*(alert|sendMsg|sendmsg|setInput|setinput|appendInput|appendinput|toggle|show|hide|showOnly|showonly|copy|confirm)\s*\(/i;

  function sanitize(html) {
    var doc = document.implementation.createHTMLDocument('');
    var holder = doc.createElement('div');
    holder.innerHTML = html;
    var nodes = [];
    var walker = doc.createTreeWalker(holder, NodeFilter.SHOW_ELEMENT, null);
    while (walker.nextNode()) nodes.push(walker.currentNode);
    nodes.forEach(function (el) {
      var tag = el.tagName.toUpperCase();
      if (tag === 'SCRIPT' || tag === 'IFRAME' || tag === 'OBJECT' || tag === 'EMBED' || tag === 'LINK' || tag === 'META' || tag === 'STYLE') {
        if (el.parentNode) el.parentNode.removeChild(el);
        return;
      }
      var attrs = Array.prototype.slice.call(el.attributes);
      attrs.forEach(function (a) {
        var n = a.name.toLowerCase();
        if (n.indexOf('on') === 0) {
          if (n === 'onclick' && ALLOWED_CLICK.test(a.value)) return;
          el.removeAttribute(a.name);
          return;
        }
        if (n === 'href' || n === 'src' || n === 'action' || n === 'formaction') {
          var v = String(a.value || '');
          if (/^\s*javascript:/i.test(v)) { el.removeAttribute(a.name); return; }
          if (/^\s*data:/i.test(v)) {
            var mediaTag = tag === 'IMG' || tag === 'AUDIO' || tag === 'VIDEO' || tag === 'SOURCE';
            if (!(mediaTag && /^\s*data:(image|audio|video)\//i.test(v))) el.removeAttribute(a.name);
          }
        }
      });
    });
    return holder.innerHTML;
  }

  function mediaTag(url, alt) {
    var u = String(url || '');
    if (/\.(png|jpe?g|gif|webp|avif|bmp)(\?|#|$)/i.test(u)) {
      return '<img class="zy-img" src="' + u.replace(/"/g, '&quot;') + '" alt="' + (alt || '') + '" loading="lazy" referrerpolicy="no-referrer">';
    }
    if (/\.(mp3|wav|ogg|m4a|aac|flac|opus)(\?|#|$)/i.test(u)) {
      return '<audio class="zy-audio" controls preload="none" src="' + u.replace(/"/g, '&quot;') + '"></audio>';
    }
    if (/\.(mp4|webm|mov)(\?|#|$)/i.test(u)) {
      return '<video class="zy-video" controls playsinline preload="none" src="' + u.replace(/"/g, '&quot;') + '"></video>';
    }
    return '';
  }

  function render(raw, rules) {
    var src = applyRules(raw, rules);
    var ex = extractIslands(src);
    var html = markdownToHtml(ex.html, ex.islands);
    return sanitize(html);
  }

  /* ---------------- iframe 文档 ---------------- */

  var BASE_CSS = [
    '*{box-sizing:border-box}',
    'html,body{margin:0;padding:0;background:#0b0b0e;color:#d1d1d6;',
    'font-family:"Microsoft YaHei","PingFang SC","Segoe UI",sans-serif;font-size:13.5px;line-height:1.8;word-break:break-word}',
    'body{padding:14px}',
    '.chat-page{max-width:860px;margin:0 auto;display:flex;flex-direction:column;gap:10px}',
    '.assistant-msg{color:#d1d1d6}',
    '.assistant-msg p{margin:0 0 8px}',
    '.assistant-msg a{color:#88a2b9}',
    '.assistant-msg code{background:#1a1a22;padding:1px 5px;border-radius:4px;font-size:12px}',
    '.assistant-msg img{max-width:100%;border-radius:6px}',
    '.zy-img{max-width:100%;height:auto;border-radius:12px;display:block;margin:8px 0;background:#15151a}',
    '.zy-audio{width:100%;margin:8px 0;height:42px;border-radius:10px;background:#15151a}',
    '.zy-video{max-width:100%;border-radius:12px;display:block;margin:8px 0;background:#000}',
    '.zy-media-cap{display:block;font-size:11px;color:#7e7e8a;margin-top:-4px}',
    '.assistant-msg table{border-collapse:collapse;width:100%;margin:6px 0}',
    '.assistant-msg td,.assistant-msg th{border:1px solid #2e2e38;padding:4px 8px;font-size:12.5px}',
    '.zy-toast{position:fixed;left:50%;bottom:18px;transform:translateX(-50%);background:#26262e;border:1px solid #3a3a46;',
    'color:#e8e8ee;padding:8px 14px;border-radius:8px;font-size:12.5px;opacity:0;transition:opacity .18s;pointer-events:none;z-index:9999}',
    '.zy-toast.show{opacity:1}',
    '.zy-composer{position:sticky;bottom:0;margin-top:12px;background:#141418;border:1px solid #2a2a33;border-radius:8px;',
    'display:flex;gap:8px;padding:7px 9px;align-items:center}',
    '.zy-input{flex:1;min-height:30px;line-height:1.6;color:#8f8f9a;font-size:12.5px;padding:3px 2px;outline:none}',
    '.zy-input:not(:empty){color:#e6e6ee}',
    '.zy-send{flex:none;background:#3a2a22;border:1px solid #6a4530;color:#e8834a;border-radius:6px;padding:4px 12px;font-size:12px;cursor:pointer}',
    '.zy-send:active{transform:scale(.97)}',
    'select,input[type=text],input:not([type]),textarea{background:#15151a;border:1px solid #33333a;border-radius:5px;color:#ddd;',
    'font-size:12px;padding:5px 7px;outline:none}',
    'select option{background:#15151a;color:#ddd}',
    'button,div[onclick],span[onclick]{cursor:pointer}',
    'body.zy-export{padding:24px;background:#0b0b0e}'
  ].join('');

  var COMPOSER_HTML = '<div class="zy-composer"><div class="zy-input" id="zy-input" contenteditable="true"></div>' +
    '<div class="zy-send" onclick="zySendComposer()">发送</div></div>';

  var PREVIEW_SCRIPT = [
    '(function(){',
    'var toastEl=document.createElement("div");toastEl.className="zy-toast";document.body.appendChild(toastEl);var tId;',
    'function toast(msg){toastEl.textContent=msg;toastEl.classList.add("show");clearTimeout(tId);tId=setTimeout(function(){toastEl.classList.remove("show")},2200);}',
    'function resolve(v){return String(v==null?"":v).replace(/\\{([a-zA-Z_][\\w-]*)\\}/g,function(m,id){',
    'var el=document.getElementById(id);',
    'if(el){if(el.tagName==="SELECT")return el.value;',
    'if(el.tagName==="INPUT"){var t=(el.type||"").toLowerCase();',
    'if(t==="checkbox"){var all=document.querySelectorAll("[data-zy-bind=\\""+id+"\\"],input[name=\\""+id+"\\"]");var out=[];for(var i=0;i<all.length;i++){if(all[i].type==="checkbox"&&all[i].checked)out.push(all[i].value);}return out.join(",");}',
    'if(t==="radio"){var r=document.querySelector("input[name=\\""+id+"\\"]:checked");return r?r.value:"";}',
    'return el.value;}',
    'return el.value||"";}',
    'var g=document.querySelector("input[name=\\""+id+"\\"]:checked");if(g)return g.value;',
    'var bs=document.querySelectorAll("[data-zy-bind=\\""+id+"\\"]");var ck=[];for(var j=0;j<bs.length;j++){if(bs[j].type==="checkbox"&&bs[j].checked)ck.push(bs[j].value);}if(ck.length)return ck.join(",");',
    'return "";})}',
    'function post(act,text){try{parent.postMessage({type:"zy-sim",act:act,text:text},"*");}catch(e){}}',
    'window.alert=function(m){toast(String(m));};',
    'window.sendMsg=function(t){var v=resolve(t);var inp=document.getElementById("zy-input");if(inp)inp.textContent="";post("sendMsg",v);toast("已模拟发送："+v);};',
    'window.setInput=function(t){var v=resolve(t);var inp=document.getElementById("zy-input");if(inp)inp.textContent=v;post("setInput",v);toast("已填入输入框");};',
    'window.appendInput=function(t){var v=resolve(t);var inp=document.getElementById("zy-input");if(inp)inp.textContent+=v;post("appendInput",v);toast("已追加到输入框");};',
    'window.copy=function(t){var v=resolve(t);try{if(navigator.clipboard&&navigator.clipboard.writeText){navigator.clipboard.writeText(v).then(function(){toast("已复制")},function(){toast("复制失败")});}else{throw 0;}}catch(e){toast("复制失败");}};',
    'window.toggle=function(id){var el=document.querySelector("[data-toggle=\\""+id+"\\"]");if(!el)return;el.style.display=(el.style.display==="none"?"":"none");};',
    'window.show=function(id){var el=document.querySelector("[data-toggle=\\""+id+"\\"]");if(el)el.style.display="";};',
    'window.hide=function(id){var el=document.querySelector("[data-toggle=\\""+id+"\\"]");if(el)el.style.display="none";};',
    'window.showOnly=function(group,id){var els=document.querySelectorAll("[data-tab-group=\\""+group+"\\"]");for(var i=0;i<els.length;i++){els[i].style.display=(els[i].getAttribute("data-tab-id")===id)?"":"none";}};',
    'var nativeConfirm=window.confirm?window.confirm.bind(window):null;',
    'window.confirm=function(msg,act,payload){var yes=nativeConfirm?nativeConfirm(msg):true;if(yes&&typeof window[act]==="function")window[act](payload);};',
    'function initToggles(){var els=document.querySelectorAll("[data-toggle-default=\\"closed\\"]");for(var i=0;i<els.length;i++)els[i].style.display="none";}',
    'window.zySendComposer=function(){var inp=document.getElementById("zy-input");if(inp&&inp.textContent.trim()){window.sendMsg(inp.textContent);}};',
    'function boot(){initToggles();var inp=document.getElementById("zy-input");if(inp){inp.addEventListener("input",function(){inp.style.color=inp.textContent?"#e6e6ee":"";});}}',
    'if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",boot);else boot();',
    '})();'
  ].join('\n');

  function buildDoc(contentHtml, css, opts) {
    opts = opts || {};
    var style = css ? '<style>' + str(css).replace(/<\/style>/gi, '') + '</style>' : '';
    var bodyClass = opts.export ? ' class="zy-export"' : '';
    var composer = opts.composer === false ? '' : COMPOSER_HTML;
    return '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">' +
      '<style>' + BASE_CSS + '</style>' + style + '</head><body' + bodyClass + '>' +
      '<div class="chat-page"><div class="assistant-msg" id="assistant-msg">' + contentHtml + '</div></div>' +
      composer + '<script>' + PREVIEW_SCRIPT + '<\/script></body></html>';
  }

  global.ZYPreview = {
    render: render,
    mediaTag: mediaTag,
    buildDoc: buildDoc,
    baseCss: BASE_CSS
  };
})(window);
