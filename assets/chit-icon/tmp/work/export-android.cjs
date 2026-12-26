const fs=require('fs');
const {Resvg}=require('~/.codex/skills/app-icon-gen/scripts/node_modules/@resvg/resvg-js');
const root='~/Projects/chit';const res=root+'/app/src/main/res';
for(const [density,size] of Object.entries({mdpi:48,hdpi:72,xhdpi:96,xxhdpi:144,xxxhdpi:192})){
 fs.mkdirSync(`${res}/mipmap-${density}`,{recursive:true});
 for(const [name,file] of [['ic_launcher','chit-icon.preview.svg'],['ic_launcher_round','chit-icon.preview.svg']]){
 let svg=fs.readFileSync(`${root}/assets/chit-icon/${file}`,'utf8');
 if(name.endsWith('_round')) svg=svg.replace(/<svg([^>]*)>/,'<svg$1><defs><clipPath id="androidCircle"><circle cx="512" cy="512" r="512"/></clipPath></defs><g clip-path="url(#androidCircle)">').replace('</svg>','</g></svg>');
 fs.writeFileSync(`${res}/mipmap-${density}/${name}.png`,new Resvg(svg,{fitTo:{mode:'width',value:size}}).render().asPng());
 }
}
fs.mkdirSync(`${res}/mipmap-anydpi-v26`,{recursive:true});
fs.mkdirSync(`${res}/mipmap-anydpi-v33`,{recursive:true});
const vector=(color)=>`<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108"><path android:strokeColor="${color}" android:strokeWidth="6" android:strokeLineCap="round" android:fillColor="@android:color/transparent" android:pathData="M36,32h36M36,44h36M40,32c25,0 25,24 0,24l24,23"/></vector>`;
fs.writeFileSync(`${res}/drawable/chit_icon_foreground.xml`,vector('#843650'));
fs.writeFileSync(`${res}/drawable/chit_icon_monochrome.xml`,vector('#000000'));
fs.writeFileSync(`${res}/drawable/chit_icon_background.xml`,'<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle"><solid android:color="#f8d9e5"/></shape>');
for(const version of [26,33]) for(const name of ['ic_launcher','ic_launcher_round']) fs.writeFileSync(`${res}/mipmap-anydpi-v${version}/${name}.xml`,`<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@drawable/chit_icon_background"/><foreground android:drawable="@drawable/chit_icon_foreground"/>${version===33?'<monochrome android:drawable="@drawable/chit_icon_monochrome"/>':''}</adaptive-icon>`);
fs.writeFileSync(`${root}/assets/chit-icon/tmp/work/review-64.png`,new Resvg(fs.readFileSync(`${root}/assets/chit-icon/chit-icon.preview.svg`,'utf8'),{fitTo:{mode:'width',value:64}}).render().asPng());
