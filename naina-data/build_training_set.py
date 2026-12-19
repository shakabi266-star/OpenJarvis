#!/usr/bin/env python3
"""
Builds the Naina phone-control training set.

Each record is   utterance  ->  the exact JSON the app's brain must answer with:
    {"say": "...", "actions": [ {"type": ...}, ... ], "done": true|false}
Action names and fields are the ones PhoneController.kt really executes, so a model
trained on this file can drive the app directly.

Only commands the app can actually do are generated. Slot values (app, contact, time, ...)
are really filled in, unlike a template-only dataset.

    python3 build_training_set.py            # writes naina_commands_train.jsonl / _val.jsonl
"""
import json
import random
from pathlib import Path

random.seed(7)
OUT = Path(__file__).parent

# ---------------------------------------------------------------- allowlist (must match PhoneController.kt)
ALLOWED = {
    "open_app": ["name"], "open_url": ["url"], "search_web": ["query"], "call": ["to"], "dial": ["to"],
    "sms": ["to", "text"], "set_alarm": ["hour", "minute", "label"], "set_timer": ["seconds", "label"],
    "flashlight": ["on"], "volume": ["direction"], "open_settings": ["page"], "device_info": [],
    "read_screen": [], "click_text": ["text"], "scroll": ["direction"], "back": [], "home": [],
    "recents": [], "notifications": [], "quick_settings": [], "lock_screen": [], "screenshot": [],
}

rows = []


def add(utt, say, actions, done=True):
    rows.append({"utterance": utt.strip(), "response": {"say": say, "actions": actions, "done": done}})


def act(t, **kw):
    return dict(type=t, **kw)


def fill(templates, values, n_per_value=None):
    """yield (utterance, value) for every template x value (optionally sub-sampled)."""
    for v in values:
        ts = templates if n_per_value is None else random.sample(templates, min(n_per_value, len(templates)))
        for t in ts:
            yield t.format(**v) if isinstance(v, dict) else t.format(v), v


# ---------------------------------------------------------------- open app
APPS = [  # (canonical label used by the app, spoken forms, what Naina says)
    ("WhatsApp", ["व्हाट्सएप", "व्हाट्सऐप", "WhatsApp", "whatsapp"], "व्हाट्सएप"),
    ("YouTube", ["यूट्यूब", "YouTube", "youtube"], "यूट्यूब"),
    ("Chrome|Browser|Internet", ["क्रोम", "Chrome", "chrome", "ब्राउज़र", "browser"], "क्रोम"),
    ("Camera", ["कैमरा", "Camera", "camera"], "कैमरा"),
    ("Gallery|Photos", ["गैलरी", "Gallery", "gallery", "फोटो", "photos"], "गैलरी"),
    ("Calculator", ["कैलकुलेटर", "Calculator", "calculator"], "कैलकुलेटर"),
    ("Clock", ["घड़ी", "Clock", "clock"], "घड़ी"),
    ("Calendar", ["कैलेंडर", "Calendar", "calendar"], "कैलेंडर"),
    ("Maps", ["मैप्स", "नक्शा", "Maps", "maps"], "मैप्स"),
    ("Files|File Manager", ["फाइल्स", "Files", "files", "फाइल मैनेजर"], "फाइल्स"),
    ("Contacts", ["कॉन्टैक्ट्स", "Contacts", "contacts"], "कॉन्टैक्ट्स"),
    ("Phone|Dialer", ["डायलर", "dialer"], "डायलर"),
    ("Messages|Messaging", ["मैसेज", "Messages", "messages"], "मैसेज"),
    ("Music", ["म्यूजिक", "संगीत", "Music", "music"], "म्यूजिक"),
    ("Play Store", ["प्ले स्टोर", "Play Store", "play store"], "प्ले स्टोर"),
    ("Gmail", ["जीमेल", "Gmail", "gmail"], "जीमेल"),
    ("Instagram", ["इंस्टाग्राम", "Instagram", "instagram"], "इंस्टाग्राम"),
    ("Facebook", ["फेसबुक", "Facebook", "facebook"], "फेसबुक"),
    ("Telegram", ["टेलीग्राम", "Telegram", "telegram"], "टेलीग्राम"),
    ("Spotify", ["स्पॉटिफाई", "Spotify", "spotify"], "स्पॉटिफाई"),
    ("Netflix", ["नेटफ्लिक्स", "Netflix", "netflix"], "नेटफ्लिक्स"),
]
OPEN_T = [
    "{a} खोलो", "{a} खोल दो", "{a} खोलिए", "{a} चालू करो", "{a} शुरू करो", "{a} चलाओ", "{a} ऐप खोल दो",
    "जरा {a} खोलना", "मुझे {a} पर जाना है", "{a} पर जाओ", "{a} लगाओ", "प्लीज़ {a} खोलो",
    "open {a}", "launch {a}", "start {a}", "please open {a}", "{a} open karo", "{a} kholo", "{a} chalu karo",
]
for label, spoken, say in APPS:
    for a in spoken:
        for t in random.sample(OPEN_T, 6):
            add(t.format(a=a), f"{say} खोल रही हूँ", [act("open_app", name=label)])

# ---------------------------------------------------------------- calls and messages
PEOPLE = ["मम्मी", "पापा", "भैया", "दीदी", "दादी", "नानी", "चाचा", "मामा", "दोस्त", "ऑफिस", "राहुल", "प्रिया",
          "अमित", "सीमा", "mummy", "papa", "bhaiya", "didi", "office", "rahul", "priya", "amit"]
CALL_T = ["{c} को फ़ोन लगाओ", "{c} को फोन करो", "{c} को कॉल करो", "{c} को कॉल लगाओ", "{c} से बात करनी है",
          "call {c}", "{c} ko call karo", "{c} ko phone lagao", "phone {c}"]
for c in PEOPLE:
    for t in random.sample(CALL_T, 5):
        add(t.format(c=c), f"{c} को फ़ोन लगा रही हूँ", [act("call", to=c)])
DIAL_T = ["{c} का नंबर डायल करो", "{c} का नंबर मिलाओ बिना कॉल किए", "dial {c} but don't call yet"]
for c in PEOPLE[:12]:
    add(random.choice(DIAL_T).format(c=c), f"{c} का नंबर खोल रही हूँ", [act("dial", to=c)])

MSGS = ["मैं रास्ते में हूँ", "मैं थोड़ी देर में आता हूँ", "खाना खा लिया", "मीटिंग में हूँ बाद में बात करता हूँ",
        "घर पहुँच गया", "कल मिलते हैं", "happy birthday", "I will call you later", "ok thanks", "मैं कल आऊँगा"]
SMS_T = ["{c} को मैसेज भेजो कि {m}", "{c} को लिखो कि {m}", "{c} को संदेश भेजो कि {m}",
         "{c} ko message bhejo ki {m}", "send a message to {c} saying {m}", "text {c} that {m}"]
for c in PEOPLE:
    for t in random.sample(SMS_T, 3):
        m = random.choice(MSGS)
        add(t.format(c=c, m=m), f"{c} को मैसेज भेज रही हूँ", [act("sms", to=c, text=m)])

# ---------------------------------------------------------------- alarm / timer
HI_HOUR = {1: "एक", 2: "दो", 3: "तीन", 4: "चार", 5: "पाँच", 6: "छह", 7: "सात", 8: "आठ", 9: "नौ", 10: "दस",
           11: "ग्यारह", 12: "बारह"}
ALARMS = []  # (hour24, minute, spoken forms)
for h12 in range(1, 13):
    for period, base, word in (("am", 0, "सुबह"), ("pm", 12, "शाम")):
        h24 = (h12 % 12) + base
        ALARMS.append((h24, 0, [f"{word} {HI_HOUR[h12]} बजे", f"{h12} {period.upper()}"]))
ALARMS += [(6, 30, ["सुबह साढ़े छह बजे", "6:30 AM"]), (7, 30, ["सुबह साढ़े सात बजे", "7:30 AM"]),
           (5, 15, ["सुबह सवा पाँच बजे", "5:15 AM"]), (4, 45, ["सुबह पौने पाँच बजे", "4:45 AM"]),
           (21, 0, ["रात नौ बजे", "9 PM"]), (22, 30, ["रात साढ़े दस बजे", "10:30 PM"]),
           (13, 0, ["दोपहर एक बजे", "1 PM"]), (14, 30, ["दोपहर ढाई बजे", "2:30 PM"])]
ALARM_T = ["{t} का अलार्म लगाओ", "{t} अलार्म सेट करो", "{t} जगाना", "{t} का अलार्म", "wake me up at {t}",
           "set an alarm for {t}", "{t} ka alarm lagao"]
for h, m, forms in ALARMS:
    for t in forms:
        add(random.choice(ALARM_T).format(t=t), f"अलार्म {h:02d}:{m:02d} पर लगा दिया",
            [act("set_alarm", hour=h, minute=m, label="Naina")])

HI_NUM = {1: "एक", 2: "दो", 3: "तीन", 5: "पाँच", 10: "दस", 15: "पंद्रह", 20: "बीस", 30: "तीस", 45: "पैंतालीस"}
TIMER_T = ["{n} मिनट का टाइमर लगाओ", "{n} मिनट का टाइमर", "{n} मिनट बाद बताना", "set a timer for {n} minutes",
           "{n} minute ka timer lagao"]
for n in (1, 2, 3, 5, 10, 15, 20, 30, 45):
    for spoken in ({str(n), HI_NUM.get(n, str(n))}):
        add(random.choice(TIMER_T).format(n=spoken), f"{n} मिनट का टाइमर लगा दिया",
            [act("set_timer", seconds=n * 60, label="Naina")])
for s in (10, 30, 45):
    add(f"{s} सेकंड का टाइमर लगाओ", f"{s} सेकंड का टाइमर लगा दिया", [act("set_timer", seconds=s, label="Naina")])

# ---------------------------------------------------------------- device switches
for u in ["टॉर्च चालू करो", "टॉर्च जला दो", "टॉर्च ऑन करो", "फ्लैशलाइट ऑन करो", "torch on karo", "turn on the flashlight",
          "switch on torch", "टॉर्च जलाओ", "flashlight chalu karo", "अंधेरा है टॉर्च जला दो"]:
    add(u, "टॉर्च चालू", [act("flashlight", on=True)])
for u in ["टॉर्च बंद करो", "टॉर्च बुझा दो", "टॉर्च ऑफ करो", "फ्लैशलाइट ऑफ करो", "torch off karo", "turn off the flashlight",
          "switch off torch", "टॉर्च बंद कर दो", "flashlight band karo"]:
    add(u, "टॉर्च बंद", [act("flashlight", on=False)])

VOL = {
    "up": ["आवाज़ बढ़ाओ", "वॉल्यूम बढ़ाओ", "आवाज़ तेज़ करो", "आवाज़ ज़्यादा करो", "volume badhao", "increase the volume",
           "volume up", "आवाज़ थोड़ी बढ़ा दो"],
    "down": ["आवाज़ कम करो", "वॉल्यूम कम करो", "आवाज़ धीमी करो", "आवाज़ घटाओ", "volume kam karo", "decrease the volume",
             "volume down", "आवाज़ थोड़ी कम कर दो"],
    "mute": ["म्यूट करो", "आवाज़ बंद करो", "फोन म्यूट कर दो", "mute the phone", "mute karo", "साइलेंट कर दो"],
    "unmute": ["अनम्यूट करो", "आवाज़ चालू करो", "आवाज़ वापस लाओ", "unmute the phone", "unmute karo"],
}
SAY_VOL = {"up": "आवाज़ बढ़ा दी", "down": "आवाज़ कम कर दी", "mute": "आवाज़ बंद", "unmute": "आवाज़ चालू"}
for d, us in VOL.items():
    for u in us:
        add(u, SAY_VOL[d], [act("volume", direction=d)])

SETTINGS = {
    "wifi": ["वाईफाई", "वाई-फाई", "wifi", "Wi-Fi"], "bluetooth": ["ब्लूटूथ", "bluetooth", "Bluetooth"],
    "display": ["डिस्प्ले", "ब्राइटनेस", "display", "brightness"], "volume": ["साउंड", "आवाज़", "sound"],
    "battery": ["बैटरी", "battery"], "location": ["लोकेशन", "location"], "apps": ["ऐप्स", "apps"],
    "internet": ["इंटरनेट", "मोबाइल डेटा", "internet", "mobile data"],
    "main": ["सेटिंग", "settings"],
}
SET_T = ["{p} की सेटिंग खोलो", "{p} सेटिंग्स दिखाओ", "{p} की सेटिंग दिखाओ", "open {p} settings", "{p} settings kholo",
         "go to {p} settings"]
for page, names in SETTINGS.items():
    if page == "main":  # "{p} की सेटिंग" would read "सेटिंग की सेटिंग": use plain phrases instead
        for u in ["सेटिंग खोलो", "सेटिंग्स खोलो", "फोन की सेटिंग खोलो", "open settings", "settings kholo", "सेटिंग दिखाओ"]:
            add(u, "सेटिंग खोल रही हूँ", [act("open_settings", page="main")])
        continue
    for n in names:
        for t in random.sample(SET_T, 2):
            add(t.format(p=n), "सेटिंग खोल रही हूँ", [act("open_settings", page=page)])

# ---------------------------------------------------------------- info, navigation
for u in ["अभी कितने बजे हैं", "समय बताओ", "टाइम क्या हुआ है", "what time is it", "tell me the time", "आज तारीख क्या है",
          "आज कौन सा दिन है", "दिन और समय बताओ", "बैटरी कितनी बची है", "बैटरी कितनी है", "battery kitni hai",
          "फोन चार्ज कितना है", "how much battery is left", "बैटरी प्रतिशत बताओ", "चार्जिंग कितनी है"]:
    add(u, "", [act("device_info")], done=False)

NAV = {
    "back": ["पीछे जाओ", "वापस जाओ", "पिछली स्क्रीन पर जाओ", "go back", "back दबाओ", "बैक करो"],
    "home": ["होम पर जाओ", "होम स्क्रीन पर जाओ", "होम करो", "go home", "home दबाओ"],
    "recents": ["रिसेंट ऐप्स दिखाओ", "सारे खुले ऐप दिखाओ", "show recent apps"],
    "notifications": ["नोटिफिकेशन दिखाओ", "सूचनाएँ दिखाओ", "show notifications"],
    "quick_settings": ["क्विक सेटिंग्स खोलो", "quick settings kholo"],
    "screenshot": ["स्क्रीनशॉट लो", "स्क्रीनशॉट ले लो", "take a screenshot", "screenshot lo"],
    "lock_screen": ["स्क्रीन लॉक करो", "फोन लॉक कर दो", "lock the phone", "lock karo"],
}
for t, us in NAV.items():
    for u in us:
        add(u, "ठीक है", [act(t)])
for d, us in {"down": ["नीचे स्क्रॉल करो", "scroll down", "स्क्रॉल करो", "और नीचे स्क्रॉल करो"],
              "up": ["ऊपर स्क्रॉल करो", "scroll up", "वापस ऊपर स्क्रॉल करो"]}.items():
    for u in us:
        add(u, "ठीक है", [act("scroll", direction=d)])

# ---------------------------------------------------------------- web
QUERIES = ["आज का मौसम", "पास का अस्पताल", "भारत की राजधानी", "best biryani recipe", "क्रिकेट स्कोर", "petrol price today",
           "ट्रेन का समय", "आलू पराठा कैसे बनाएँ", "nearest petrol pump", "आज की ख़बरें"]
SEARCH_T = ["{q} खोजो", "{q} सर्च करो", "{q} ढूँढो", "search for {q}", "{q} search karo", "{q} के बारे में जानकारी दो",
            "गूगल पर {q} सर्च करो"]
for q in QUERIES:
    for t in random.sample(SEARCH_T, 3):
        add(t.format(q=q), f"{q} खोज रही हूँ", [act("search_web", query=q)])
URLS = ["https://www.wikipedia.org", "https://www.google.com", "https://news.google.com", "https://www.youtube.com"]
for u in URLS:
    for t in ["{u} खोलो", "open {u}", "{u} पर जाओ", "visit {u}"]:
        add(t.format(u=u), "वेबसाइट खोल रही हूँ", [act("open_url", url=u)])

# ---------------------------------------------------------------- validate, dedupe, write
seen, clean = set(), []
for r in rows:
    key = r["utterance"]
    if key in seen:
        continue
    seen.add(key)
    for a in r["response"]["actions"]:
        assert a["type"] in ALLOWED, a
        assert set(ALLOWED[a["type"]]) <= set(a), a
    clean.append(r)

random.shuffle(clean)
cut = int(len(clean) * 0.92)
for name, part in (("naina_commands_train.jsonl", clean[:cut]), ("naina_commands_val.jsonl", clean[cut:])):
    (OUT / name).write_text("".join(json.dumps(x, ensure_ascii=False) + "\n" for x in part), encoding="utf-8")
print(f"records: {len(clean)}  train: {cut}  val: {len(clean) - cut}")
from collections import Counter
print(Counter(a["type"] for r in clean for a in r["response"]["actions"]).most_common())
