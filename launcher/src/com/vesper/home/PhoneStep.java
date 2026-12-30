package com.vesper.home;

/**
 * The phone's page for one question of the setup (1.10): the TMDB key, or the Home button's steps, and nothing else.
 * {@link PhoneSetup} serves them and answers what they send; its whole page is at "/all", for a backup from another TV.
 */
final class PhoneStep {
    private PhoneStep() {}

    static final String TMDB_SIGN_UP = "https://www.themoviedb.org/signup";

    private static final String STYLE = "<style>h1{margin-bottom:14px}h2{font-size:16px;margin:26px 0 8px}label{display:block;font-size:15px;margin:0 0 8px}a{color:#ffb36b}"
            + "ol{margin:0 0 18px;padding-left:22px;color:#c9d1e0;font-size:15px;line-height:1.5}li{margin:0 0 9px}.warn{color:#ffd18a}"
            + "button{width:100%;padding:14px;border-radius:12px;border:0;font:inherit;font-size:16px;font-weight:600;margin:10px 0 0;background:#ffb36b;color:#1a1208}"
            + "button.ghost{background:rgba(255,255,255,.08);color:#f3f5fa;margin:0}button:disabled{opacity:.5}.msg{font-size:15px}#homecard h2{font-size:22px;margin:0 0 6px}</style>";

    /** The key: pasted here, or how to get one. */
    static String key(String token) {
        return PhoneSearch.LOOK + STYLE + "<h1>" + PhoneSetup.html(Tr.s(R.string.su_pictures)) + "</h1><div id=all>"
                + "<form id=f novalidate><label for=k>" + PhoneSetup.html(Tr.s(R.string.pk_have)) + "</label>"
                + "<input id=k type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false placeholder='" + PhoneSetup.html(Tr.s(R.string.pk_paste)) + "'>"
                + "<button id=go>" + PhoneSetup.html(Tr.s(R.string.save)) + "</button></form></div><div id=msg class=msg></div><div id=how>"
                + "<h2>" + PhoneSetup.html(Tr.s(R.string.pk_none)) + "</h2><ol>"
                + "<li>" + PhoneSetup.html(Tr.s(R.string.pk_step1, PhoneSetup.MARK1), PhoneSetup.link(TMDB_SIGN_UP, Tr.s(R.string.pk_account))) + "</li>"
                + "<li>" + PhoneSetup.html(Tr.s(R.string.pk_step2, PhoneSetup.MARK1), PhoneSetup.link(PhoneSetup.TMDB_KEYS, Tr.s(R.string.pk_page))) + "</li>"
                + "<li>" + PhoneSetup.html(Tr.s(R.string.pk_step3)) + "</li></ol>"
                + "<p>" + PhoneSetup.html(Tr.s(R.string.pk_computer)) + "</p>"
                + "<p>" + PhoneSetup.html(Tr.s(R.string.pk_backup, PhoneSetup.MARK1), "<a href='/" + token + "/all#backup'>" + PhoneSetup.html(Tr.s(R.string.pk_restore)) + "</a>") + "</p></div></div><script>"
                + "var to=" + PhoneSetup.js("/" + token + "/config") + ",busy=" + PhoneSetup.js(Tr.s(R.string.tmdb_checking)) + ",done=" + PhoneSetup.js(Tr.s(R.string.pk_done))
                + ",noTv=" + PhoneSetup.js(Tr.s(R.string.ps_no_tv)) + ",failed=" + PhoneSetup.js(Tr.s(R.string.ps_failed)) + ";"
                + "function el(i){return document.getElementById(i)}var k=el('k'),go=el('go');"
                + "function say(t,bad){el('msg').textContent=t;el('msg').className=bad?'msg err':'msg'}"
                + "el('f').onsubmit=function(e){e.preventDefault();if(go.disabled)return;if(!k.value.trim()){k.focus();return}go.disabled=true;say(busy);"
                + "fetch(to,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({tmdb:k.value})}).then(function(r){return r.json()}).then(function(d){"
                + "if(d.tmdb_saved){k.value='';el('all').style.display=el('how').style.display='none';say('\u2713 '+done)}else{go.disabled=false;say(d.error||failed,true)}})"
                + ".catch(function(){go.disabled=false;say(noTv,true)})}</script></body></html>";
    }

    /** The Home button's steps, {@code card}. */
    static String home(String token, String card) {
        return PhoneSearch.LOOK + STYLE + card + "</div><script>const B=" + PhoneSetup.js("/" + token) + ",T=" + PhoneSetup.scriptTexts() + ";" + PhoneSetup.HOME_SCRIPT + "</script></body></html>";
    }

    /** It has closed since, or the address is from another time. */
    static String closed() { return PhoneSearch.LOOK + "<h1>Vesper Home</h1><p>" + PhoneSetup.html(Tr.s(R.string.ph_over)) + "</p></div></body></html>"; }
}
