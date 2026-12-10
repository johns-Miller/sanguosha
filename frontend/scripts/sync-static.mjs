import { cpSync, existsSync, mkdirSync, rmSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

/**
 * 把 frontend/dist 同步到后端静态资源目录。
 *
 * 后端既可以直接跑 target/classes（IDE 开发模式），也可以跑打包后的 jar；
 * 两种方式都从 classpath 下的 static/ 读取前端。只执行 vite build 而不复制，
 * 就会出现「新后端 + 旧前端」：后端停在新增的询问上，旧页面却没有对应面板，
 * 玩家看起来就是卡住了。因此 build 完必须同步，这里顺手把 IDE 的
 * target/classes/static 也更新掉，运行中的后端刷新页面即可生效。
 */
const here = dirname(fileURLToPath(import.meta.url))
const dist = resolve(here, '../dist')
const backendRoot = resolve(here, '../../backend')
const targets = [resolve(backendRoot, 'src/main/resources/static')]
const classesDir = resolve(backendRoot, 'target/classes')
if (existsSync(classesDir)) targets.push(resolve(classesDir, 'static'))

if (!existsSync(dist)) {
  console.error('[sync-static] 找不到 frontend/dist，请先执行 vite build')
  process.exit(1)
}

for (const target of targets) {
  rmSync(target, { recursive: true, force: true })
  mkdirSync(target, { recursive: true })
  cpSync(dist, target, { recursive: true })
  console.log(`[sync-static] ${dist} -> ${target}`)
}
