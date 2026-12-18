import { chromium } from "playwright-core";
import AxeBuilder from "@axe-core/playwright";
import { randomUUID } from "node:crypto";
import assert from "node:assert/strict";
const url = process.env.SX_BROWSER_URL;
assert.match(url, /^http:\/\/127\.0\.0\.1:\d+$/);
const browser = await chromium.launch({channel:"msedge",headless:true});
try {
 const context = await browser.newContext();
 const page = await context.newPage();
 page.setDefaultTimeout(90000);
 page.on("response",r=>{if(r.url().includes("/api/")) console.log(r.status(),new URL(r.url()).pathname)});
 page.on("requestfailed",r=>console.log("request failed",new URL(r.url()).pathname,r.failure()?.errorText));
 page.on("pageerror",e=>console.log("page error",e.name));
 const click = name => page.getByRole("button",{name}).click();
 const name = page.locator('input[name="name"]');
 const audit = async screen => {
   const {violations} = await new AxeBuilder({page}).withTags(["wcag2a","wcag2aa","wcag21aa"]).analyze();
   console.log(screen, "accessibility", violations.map(v=>[v.id,v.impact,v.nodes.length]));
 };
 await page.goto(url);
 await page.getByRole("heading",{name:"Sign in"}).waitFor();
 await audit("Login");
 await click("Create a local account");
 const email = randomUUID()+"@example.test", password = randomUUID()+"Ab1!";
 async function fill(){
  await page.locator('[name=email]').fill(email);
  await page.locator('[name=password]').fill(password);
 }
 await fill();
 await click("Create account");
 await name.fill("Release pilot");
 await click("Create organization");
 await click("New project");
 await name.fill("Private staging");
 await click("Save project");
 await click("Open project");
 await page.getByText("Cortex",{exact:true}).first().waitFor();
 await audit("Project");
 await page.reload();
 await page.getByText("Private staging",{exact:true}).first().waitFor();
 await click("Sign out");
 await fill();
 await click(/^Sign in/);
 await page.getByText("Private staging",{exact:true}).first().waitFor();
 console.log("PASS registration, organization, project, reload, logout and login");
 const times=[];
 const base = await context.request.get(url+"/api/v1/system/status");
 assert.equal(base.status(),200);
 for(let i=0;i<5;i++){
   await Promise.all(Array.from({length:4},async()=>{
     const start=performance.now();
     const result=await context.request.get(url+"/api/v1/system/status");
     assert.equal(result.status(),200);
     times.push(performance.now()-start);
   }));
 }
 times.sort((a,b)=>a-b);
 console.log("20 status requests, concurrency 4, p95 ms", Math.round(times[18]));
} finally { await browser.close(); }
