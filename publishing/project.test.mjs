import test from "node:test"
import assert from "node:assert/strict"
import { chromium } from "playwright-core"
import { draft, project, fillCF } from "./project.mjs"

test("only create a draft after 404", async () => {
  for (const status of [200, 401, 403, 429, 500]) {
    await assert.rejects(draft("test", async (_, opts) => {
      assert.equal(opts.method, undefined)
      return new Response(null, { status })
    }), /Slug|Lookup/)
  }
  const id = await draft("test", async (url, opts) => {
    if (!opts.method) return new Response(null, { status: 404 })
    assert.equal(url, "https://api.modrinth.com/v2/project")
    assert.equal(opts.method, "POST")
    const data = JSON.parse(opts.body.get("data"))
    assert.equal(data.is_draft, true)
    assert.deepEqual(data.initial_versions, [])
    assert.equal(opts.body.get("icon").type, "image/png")
    return Response.json({ id: "demo", slug: project.slug, status: "draft" })
  })
  assert.equal(id, "demo")
})

test("Edge form fixture", async t => {
  const browser = await chromium.launch({ channel: "msedge" })
  t.after(() => browser.close())
  const page = await browser.newPage()
  await page.setContent(`<label>Project Name<input></label><label>Summary<textarea></textarea></label>
    <input type=file><label>Class<select><option>Choose</option><option>Mods</option></select></label>
    <label>Main category<select><option>Choose</option><option>Miscellaneous</option></select></label>`)
  await fillCF(page)
  assert.equal(await page.getByLabel("Project Name").inputValue(), project.title)
  assert.equal(await page.getByLabel("Summary").inputValue(), project.description)
  assert.equal(await page.getByLabel("Class").inputValue(), "Mods")
  assert.equal(await page.getByLabel("Main category").inputValue(), "Miscellaneous")
  assert.match(await page.locator("input[type=file]").inputValue(), /erratum-512.png$/)
  await page.setContent("<textarea></textarea>")
  await fillCF(page)
  assert.equal(await page.locator("textarea").inputValue(), project.body)
  await assert.rejects(fillCF(page), /already has content/)
  await page.setContent("<label>License<select><option>Choose</option><option>Apache License 2.0</option></select></label>")
  await fillCF(page)
  assert.equal(await page.getByLabel("License").inputValue(), "Apache License 2.0")
})
