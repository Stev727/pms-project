#!/usr/bin/env node
/**
 * object-inspect 浏览器兼容补丁（postinstall 自动执行，幂等）
 *
 * 背景：Vite(rolldown) 构建时把 Node 内置模块 'util' 外部化为「访问属性即抛错」的代理。
 * qs 的传递依赖 object-inspect 在模块顶层执行 require('util').inspect 和 .custom 属性访问，
 * 导致构建产物启动即崩（页面无限转圈、无法登录）。
 * Vite 的 resolve.alias 在 rolldown 原生解析下无法抢先拦截内置模块，因此直接打补丁兜底。
 */
const fs = require('node:fs');
const path = require('node:path');

const base = path.join(__dirname, '..', 'node_modules', 'object-inspect');
if (!fs.existsSync(base)) {
    console.log('[patch-object-inspect] node_modules/object-inspect 不存在，跳过');
    process.exit(0);
}

let patched = 0;

// 1) util.inspect.js：require('util').inspect 属性访问会抛错
const p1 = path.join(base, 'util.inspect.js');
if (fs.existsSync(p1)) {
    let s = fs.readFileSync(p1, 'utf-8');
    if (!s.includes('BROWSER-COMPAT-PATCH')) {
        const old = "module.exports = require('util').inspect;";
        if (s.includes(old)) {
            s = s.replace(
                old,
                "// BROWSER-COMPAT-PATCH: Vite 构建中 require('util') 为外部化代理，访问属性即抛错，需兜底\n"
                + 'try {\n'
                + "    module.exports = require('util').inspect;\n"
                + '} catch (e) {\n'
                + '    module.exports = function inspect(obj) { return String(obj); };\n'
                + '}\n'
            );
            fs.writeFileSync(p1, s);
            patched++;
        }
    }
}

// 2) index.js：utilInspect.custom 属性访问兜底
const p2 = path.join(base, 'index.js');
if (fs.existsSync(p2)) {
    let s = fs.readFileSync(p2, 'utf-8');
    if (!s.includes('BROWSER-COMPAT-PATCH')) {
        const old = "var utilInspect = require('./util.inspect');\nvar inspectCustom = utilInspect.custom;";
        if (s.includes(old)) {
            s = s.replace(
                old,
                "var utilInspect = require('./util.inspect');\n"
                + '// BROWSER-COMPAT-PATCH: utilInspect 可能为外部化代理，属性访问抛错，需兜底\n'
                + 'var inspectCustom = null;\n'
                + 'try { inspectCustom = utilInspect.custom; } catch (e) { inspectCustom = null; }'
            );
            fs.writeFileSync(p2, s);
            patched++;
        }
    }
}

console.log(`[patch-object-inspect] 完成，本次修补 ${patched} 个文件`);
