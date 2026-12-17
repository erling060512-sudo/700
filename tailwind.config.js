/**
 * 专升本700词 · Tailwind 预编译配置（v2.25 入仓，青灵）
 *
 * 页面样式不是运行时 Tailwind Play CDN：v2.10 起用 Tailwind v3.4.17
 * 按 index.html 全部类名（含 JS 模板字符串里的类）预编译成静态 CSS，
 * 内嵌在 index.html 的 <style id="tw-static"> 里，离线/App 内都不依赖外网。
 *
 * 重新生成（改了类名、需要新工具类时才做；生成后把输出整段替换
 * index.html 里 <style id="tw-static"> 的内容，并跑
 * node tools/check-web.js 与 node tools/check-versions.js）：
 *
 *   npx -y tailwindcss@3.4.17 -i tailwind-input.css -o /tmp/tw-out.css --minify
 *
 * 版本必须锁 3.4.17：换大版本生成结果会变样（类名/层叠/默认值都可能不同）。
 * 本配置无自定义主题、无插件、无 dark: 类，与现行内嵌 CSS 对应；
 * v2.25 入仓时实测用本配置生成：现行内嵌 CSS 的选择器全部被覆盖
 * （仅 .-translate-x-1/2 与 .transform 的分组写法不同），多出的少量
 * 选择器来自页面字符串里形似类名的片段（如 bg-black/30 里的 bg-black），
 * 不影响现有页面——所以入仓时没有用新生成结果覆盖内嵌 CSS，页面零变化。
 * 注意：新写的工具类若不在内嵌 CSS 里不会生效（如 v2.24 的 w-[76px]
 * 当时改用自定义 CSS 实现）；要么重新生成，要么写自定义 CSS。
 */
/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ["./index.html"],
  theme: {
    extend: {},
  },
  plugins: [],
};
