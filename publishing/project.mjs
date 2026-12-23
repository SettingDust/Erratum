import { readFileSync, writeFileSync, existsSync } from "node:fs"
import { fileURLToPath } from "node:url"
import { createInterface } from "node:readline/promises"

export const project = {
  title: "Erratum", slug: "erratum",
  description: "Trace Minecraft data pack errors to the source pack, JSON file and field, with expected types and actual values.",
  body: readFileSync(new URL("../README.publish.md", import.meta.url), "utf8").trim(),
  categories: ["utility"], license_id: "Apache-2.0",
  project_type: "mod", client_side: "optional", server_side: "optional",
  is_draft: true, initial_versions: [],
}
export const icon = fileURLToPath(new URL("../erratum-512.png", import.meta.url))
const ids = new URL("ids.json", import.meta.url)
const api = "https://api.modrinth.com/v2/project"
const headers = { "User-Agent": "SettingDust/Erratum/0.1.0 (project setup)" }

export async function draft(token, request = fetch) {
  if (!token) throw Error("Set MODRINTH_TOKEN with PROJECT_CREATE scope.")
  const options = { headers: { ...headers, Authorization: token }, redirect: "error" }
  const existing = await request(`${api}/${project.slug}`, options)
  if (existing.ok) throw Error("Slug already in use. Check the dashboard before continuing.")
  if (existing.status !== 404) throw Error(`Lookup failed (${existing.status}). No project created.`)
  const form = new FormData()
  form.set("data", JSON.stringify(project))
  form.set("icon", new Blob([readFileSync(icon)], { type: "image/png" }), "icon.png")
  const result = await request(api, { ...options, method: "POST", body: form })
  if (!result.ok) throw Error(`Creation failed (${result.status}). Check the dashboard before retrying.`)
  const data = await result.json()
  if (!data.id || data.slug !== project.slug || data.status !== "draft") throw Error("Unexpected result. Check the dashboard.")
  return data.id
}

export async function fillCF(page) {
  const field = pattern => page.getByLabel(pattern).or(page.getByPlaceholder(pattern)).filter({ visible: true })
  const name = field(/^(?:enter )?(?:project |mod )?name\b/i)
  const choose = async (label, value) => {
    const control = field(label)
    if (await control.count() !== 1) return false
    if (await control.evaluate(el => el.tagName === "SELECT")) {
      await control.selectOption({ label: value })
    } else {
      await control.click()
      await page.getByRole("option", { name: value, exact: true }).click()
    }
    return true
  }
  if (await name.count() === 1) {
    if (await name.inputValue() && await name.inputValue() !== project.title) throw Error("Unexpected project name")
    await name.fill(project.title)
    await field(/summary|short description/i).fill(project.description)
    const logo = page.locator('input[type="file"]')
    if (await logo.count() === 1) await logo.setInputFiles(icon)
    await choose(/^(project )?class|^project type/i, "Mods")
    await choose(/^(main |primary )?category/i, "Miscellaneous")
    return "Check the logo and Mods / Miscellaneous, then click Next."
  }
  if (await choose(/^(project )?license/i, "Apache License 2.0")) return "Verify license and terms before creating the project."
  const editor = page.locator('textarea:visible, [contenteditable="true"]:visible')
  if (await editor.count() === 1) {
    const rich = await editor.isEditable() && await editor.getAttribute("contenteditable") === "true"
    const text = rich ? project.body.replace(/^## |^```.*$|`/gm, "") : project.body
    if ((await editor.evaluate(el => el.value ?? el.innerText)).trim()) throw Error("Editor already has content")
    await editor.fill(text)
    return "Review the description and advance to License."
  }
  return "Check the current step. Select the license and review terms yourself."
}

async function curseforge() {
  const { chromium } = await import("playwright-core")
  const browser = await chromium.launch({ channel: "msedge", headless: false })
  const input = createInterface({ input: process.stdin, output: process.stdout })
  try {
    const page = await browser.newPage()
    page.setDefaultTimeout(5000)
    await page.goto("https://authors.curseforge.com/#/projects/create/choose-game", { waitUntil: "domcontentloaded" })
    console.log("Sign in and select Minecraft. Check for existing projects first.")
    for (;;) {
      const answer = (await input.question("Enter to fill current step, numeric project ID after creation, or q to exit: ")).trim()
      if (answer === "q") return
      if (/^[1-9][0-9]*$/.test(answer)) return answer
      if (answer || !page.url().startsWith("https://authors.curseforge.com/#/projects/create/")) continue
      try { console.log(await fillCF(page)) } catch (e) { console.warn(e.message) }
    }
  } finally {
    input.close()
    await browser.close()
  }
}

async function main(mode) {
  const state = existsSync(ids) ? JSON.parse(readFileSync(ids, "utf8")) : {}
  if (!mode) return console.log({ project, icon, curseforge: "Minecraft / Mods / Miscellaneous", state })
  if (mode === "check") {
    const r = await fetch(`${api}/${project.slug}`, { headers })
    if (![200, 404].includes(r.status)) throw Error(`Lookup failed: ${r.status}`)
    return console.log(r.ok ? "Public slug occupied" : "No public match. Private drafts may exist.")
  }
  if (!["modrinth", "curseforge"].includes(mode)) throw Error("Expected check, modrinth or curseforge")
  if (state[mode]) return console.log(mode, state[mode])
  const id = mode === "modrinth" ? await draft(process.env.MODRINTH_TOKEN) : await curseforge()
  if (id) {
    console.log(mode, id)
    writeFileSync(ids, JSON.stringify({ ...state, [mode]: id }, null, 2) + "\n")
  }
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main(process.argv[2]).catch(error => { console.error(error.message); process.exitCode = 1 })
}
