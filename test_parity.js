// Runs the page's engine against the same cases as the Python engine.
const fs=require("fs"),{execFileSync}=require("child_process");
const html=fs.readFileSync(__dirname+"/link-checker.html","utf8");
const check=new Function(html.split("/*ENGINE*/")[1].split("/*END*/")[0]+";return check")();
const cases=JSON.parse(fs.readFileSync(__dirname+"/cases.json"));
const urls=cases.map(c=>c[0]);
const py=JSON.parse(execFileSync("python3",["-c","import json,sys;from linkcheck import check;print(json.dumps([check(u) for u in json.loads(sys.argv[1])]))",JSON.stringify(urls)],{cwd:__dirname}));
let bad=0;cases.forEach(([u,want],i)=>{const r=check(u);if(r.verdict!==want||JSON.stringify(r.reasons)!==JSON.stringify(py[i].reasons)){bad++;console.log("FAIL",u,r,py[i])}});
console.log(`${cases.length-bad}/${cases.length} cases match`);process.exit(bad?1:0);
