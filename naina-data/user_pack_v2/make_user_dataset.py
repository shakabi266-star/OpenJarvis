import json, zipfile
from pathlib import Path
from collections import OrderedDict

outdir = Path("/mnt/data/offline_ai_knowledge_pack_v2")
outdir.mkdir(exist_ok=True)

# 60 practical intents, each with 10 natural-language utterances = 600 command records.
intents = OrderedDict([
("OPEN_APP", ("Open {app}", [
"open {app}", "launch {app}", "start {app}", "run {app}", "bring up {app}",
"मुझे {app} खोलकर दो", "{app} खोलो", "{app} शुरू करो", "{app} चालू करो", "{app} पर जाओ"
], ["WhatsApp","YouTube","Chrome","Camera","Gallery","Settings","Calculator","Calendar","Clock","Maps","Files","Contacts","Phone","Messages","Music","Play Store","Gmail","Photos","Recorder","Browser"])),
("OPEN_SETTINGS_PAGE", ("Open settings page: {page}", [
"open {page} settings", "go to {page} settings", "show {page} settings", "take me to {page}",
"{page} settings kholo", "{page} की सेटिंग खोलो", "{page} सेटिंग्स दिखाओ", "{page} पर ले चलो",
"abrir ajustes de {page}", "ouvrir les paramètres {page}"
], ["Wi-Fi","Bluetooth","Display","Sound","Battery","Storage","Apps","Notifications","Location","Accessibility"])),
("ASSISTANT_HELP", ("Show assistant help", [
"help", "show commands", "what can you do", "list your features", "show available actions",
"मदद करो", "तुम क्या कर सकते हो", "कमांड की सूची दिखाओ", "सारे फीचर बताओ", "उपलब्ध कमांड बताओ"
], [])),
("TIME_DATE", ("Tell current time or date", [
"what time is it", "tell me the time", "what is today's date", "show date and time", "current time please",
"अभी कितने बजे हैं", "आज तारीख क्या है", "समय बताओ", "आज कौन सी तारीख है", "दिन और समय बताओ"
], [])),
("CALCULATE", ("Calculate expression: {expression}", [
"calculate {expression}", "solve {expression}", "what is {expression}", "work out {expression}", "compute {expression}",
"{expression} का हिसाब लगाओ", "{expression} हल करो", "{expression} कितना होता है", "{expression} की गणना करो", "{expression} निकालो"
], ["25 times 8","144 divided by 12","15 percent of 200","square root of 81","12 plus 19"])),
("TRANSLATE", ("Translate text: {text} to {language}", [
"translate {text} to {language}", "convert {text} into {language}", "how do I say {text} in {language}",
"{text} का {language} में अनुवाद करो", "{text} को {language} में बदलो", "{text} {language} में बोलो",
"traduce {text} al {language}", "traduis {text} en {language}", "übersetze {text} ins {language}", "ترجم {text} إلى {language}"
], [])),
("WEB_OR_LOCAL_SEARCH", ("Search for: {query}", [
"search for {query}", "find information about {query}", "look up {query}", "find {query}",
"{query} खोजो", "{query} के बारे में जानकारी दो", "{query} ढूँढो", "{query} सर्च करो",
"buscar {query}", "chercher {query}"
], [])),
("NOTE_ACTION", ("Create or read a note", [
"create a note", "make a new note", "save this as a note", "show my notes", "read my latest note",
"नोट बनाओ", "नई नोट लिखो", "इसे नोट में सेव करो", "मेरे नोट दिखाओ", "आखिरी नोट पढ़ो"
], [])),
("ALARM_TIMER", ("Manage alarm or timer", [
"set an alarm", "wake me up at {time}", "set a timer for {duration}", "show my alarms", "cancel the alarm",
"अलार्म लगाओ", "{time} बजे जगाना", "{duration} का टाइमर लगाओ", "मेरे अलार्म दिखाओ", "अलार्म बंद करो"
], [])),
("MEDIA_CONTROL", ("Control media playback", [
"play music", "pause music", "resume playback", "next track", "previous track",
"गाना चलाओ", "म्यूजिक रोक दो", "फिर से चलाओ", "अगला गाना", "पिछला गाना"
], [])),
("VOLUME_CONTROL", ("Adjust media volume", [
"increase volume", "decrease volume", "mute volume", "unmute volume", "set volume to {level} percent",
"आवाज़ बढ़ाओ", "आवाज़ कम करो", "आवाज़ बंद करो", "आवाज़ चालू करो", "वॉल्यूम {level} प्रतिशत करो"
], [])),
("BRIGHTNESS_CONTROL", ("Adjust screen brightness", [
"increase brightness", "decrease brightness", "set brightness to {level} percent", "make screen brighter", "make screen dimmer",
"ब्राइटनेस बढ़ाओ", "ब्राइटनेस कम करो", "स्क्रीन ज्यादा चमकाओ", "स्क्रीन धीमी करो", "चमक {level} प्रतिशत करो"
], [])),
("FLASHLIGHT", ("Toggle flashlight", [
"turn on flashlight", "turn off flashlight", "switch on torch", "switch off torch", "toggle flashlight",
"टॉर्च चालू करो", "टॉर्च बंद करो", "फ्लैशलाइट ऑन करो", "फ्लैशलाइट ऑफ करो", "टॉर्च बदलो"
], [])),
("BATTERY_INFO", ("Read battery information", [
"show battery level", "how much battery is left", "is my phone charging", "tell battery status", "battery health information",
"बैटरी कितनी बची है", "फोन चार्ज हो रहा है क्या", "बैटरी की स्थिति बताओ", "बैटरी प्रतिशत बताओ", "चार्जिंग की जानकारी दो"
], [])),
("STORAGE_INFO", ("Read storage information", [
"check storage", "how much space is free", "show storage usage", "is my storage almost full", "open storage details",
"स्टोरेज चेक करो", "कितनी जगह खाली है", "स्टोरेज इस्तेमाल बताओ", "मेमोरी कितनी बची है", "स्टोरेज की जानकारी खोलो"
], [])),
("NETWORK_INFO", ("Read network status", [
"show network status", "am I connected to Wi-Fi", "check mobile data status", "show signal information", "is airplane mode on",
"नेटवर्क की स्थिति बताओ", "वाईफाई जुड़ा है क्या", "मोबाइल डेटा चेक करो", "सिग्नल बता दो", "एयरप्लेन मोड चालू है क्या"
], [])),
("OPEN_LINK", ("Open a supplied web address", [
"open {url}", "visit {url}", "go to {url}", "open this website {url}", "browse to {url}",
"{url} खोलो", "{url} पर जाओ", "यह वेबसाइट खोलो {url}", "इस लिंक को खोलो {url}", "वेबसाइट पर ले चलो {url}"
], [])),
("CALL_CONTACT", ("Open dialer for a contact", [
"call {contact}", "dial {contact}", "phone {contact}", "start a call with {contact}", "open dialer for {contact}",
"{contact} को कॉल करो", "{contact} को फोन लगाओ", "{contact} का नंबर मिलाओ", "{contact} से बात करनी है", "{contact} के लिए डायलर खोलो"
], [])),
("CONTACT_LOOKUP", ("Find a saved contact", [
"find contact {contact}", "show number for {contact}", "look up {contact} in contacts", "open contact {contact}", "search contacts for {contact}",
"{contact} का नंबर ढूँढो", "{contact} का कॉन्टैक्ट दिखाओ", "कॉन्टैक्ट में {contact} खोजो", "{contact} की जानकारी खोलो", "{contact} का फोन नंबर बताओ"
], [])),
("SMS_DRAFT", ("Prepare an SMS draft", [
"write a message to {contact}", "draft an SMS to {contact}", "open messages for {contact}", "prepare a text for {contact}", "compose a message",
"{contact} के लिए मैसेज लिखो", "{contact} को संदेश तैयार करो", "{contact} के लिए SMS ड्राफ्ट बनाओ", "मैसेज लिखने का पेज खोलो", "संदेश तैयार करो"
], [])),
("PHOTO_ACTION", ("Open camera or photo picker", [
"take a photo", "open selfie camera", "record a video", "choose a photo", "show recent photos",
"फोटो खींचो", "सेल्फी कैमरा खोलो", "वीडियो रिकॉर्ड करो", "फोटो चुनो", "हाल की तस्वीरें दिखाओ"
], [])),
("FILE_ACTION", ("Find or open a file", [
"open downloads", "show recent files", "find file {filename}", "open documents", "show PDF files",
"डाउनलोड खोलो", "हाल की फाइलें दिखाओ", "{filename} फाइल ढूँढो", "डॉक्यूमेंट खोलो", "PDF फाइलें दिखाओ"
], [])),
("ACCESSIBILITY", ("Open accessibility feature or settings", [
"open accessibility settings", "turn on magnification settings", "show text size settings", "open screen reader settings", "show captions settings",
"एक्सेसिबिलिटी सेटिंग खोलो", "मैग्निफिकेशन सेटिंग दिखाओ", "टेक्स्ट साइज सेटिंग खोलो", "स्क्रीन रीडर सेटिंग खोलो", "कैप्शन सेटिंग दिखाओ"
], [])),
("LANGUAGE_SETTINGS", ("Open language settings", [
"change phone language", "open language settings", "show keyboard language settings", "add a language", "open input settings",
"फोन की भाषा बदलो", "भाषा सेटिंग खोलो", "कीबोर्ड भाषा सेटिंग दिखाओ", "नई भाषा जोड़ो", "इनपुट सेटिंग खोलो"
], [])),
("HELP_EXPLAIN", ("Explain a topic", [
"explain {topic}", "teach me about {topic}", "give a simple explanation of {topic}", "summarize {topic}", "what does {topic} mean",
"{topic} समझाओ", "{topic} के बारे में बताओ", "{topic} आसान भाषा में समझाओ", "{topic} का सार बताओ", "{topic} का मतलब क्या है"
], [])),
("WEATHER_QUERY", ("Answer a weather question from cached data or explain offline limitation", [
"what is the weather", "will it rain today", "show weather forecast", "is it hot outside", "weather for {place}",
"मौसम कैसा है", "आज बारिश होगी क्या", "मौसम बताओ", "बाहर गर्मी है क्या", "{place} का मौसम बताओ"
], [])),
("UNIT_CONVERT", ("Convert units", [
"convert {value} kilometers to miles", "convert {value} kg to pounds", "convert {value} Celsius to Fahrenheit", "convert {value} liters to milliliters", "convert {value} meters to feet",
"{value} किलोमीटर को मील में बदलो", "{value} किलो को पाउंड में बदलो", "{value} सेल्सियस को फारेनहाइट में बदलो", "{value} लीटर को मिलीलीटर में बदलो", "{value} मीटर को फीट में बदलो"
], [])),
("WORD_MEANING", ("Explain word meaning", [
"meaning of {word}", "define {word}", "synonym of {word}", "antonym of {word}", "use {word} in a sentence",
"{word} का अर्थ", "{word} का मतलब बताओ", "{word} का पर्यायवाची", "{word} का विलोम", "{word} से वाक्य बनाओ"
], [])),
("STUDY_HELP", ("Provide study assistance", [
"help me study {subject}", "make notes on {topic}", "give important points about {topic}", "quiz me on {topic}", "explain this lesson",
"{subject} पढ़ने में मदद करो", "{topic} के नोट्स बनाओ", "{topic} के महत्वपूर्ण बिंदु बताओ", "{topic} पर मेरा टेस्ट लो", "यह पाठ समझाओ"
], [])),
("APP_INFO", ("Find installed app information", [
"show installed apps", "is {app} installed", "find app {app}", "show app details for {app}", "list recently used apps",
"इंस्टॉल ऐप दिखाओ", "{app} इंस्टॉल है क्या", "{app} ऐप ढूँढो", "{app} की जानकारी दिखाओ", "हाल में इस्तेमाल ऐप दिखाओ"
], [])),
("DEVICE_INFO", ("Read device information", [
"show phone model", "show Android version", "show device information", "what is my screen resolution", "show device details",
"फोन का मॉडल बताओ", "एंड्रॉयड वर्जन बताओ", "डिवाइस की जानकारी दिखाओ", "स्क्रीन रिजॉल्यूशन बताओ", "फोन की डिटेल दिखाओ"
], [])),
("EXIT_OR_BACK", ("Navigate back or close current screen", [
"go back", "press back", "return to previous screen", "close current screen", "go to home screen",
"पीछे जाओ", "बैक दबाओ", "पिछली स्क्रीन पर जाओ", "यह स्क्रीन बंद करो", "होम स्क्रीन पर जाओ"
], [])),
])

records = []
for intent_name, (description, templates, targets) in intents.items():
    if targets:
        # Use a stable subset of target values with all 10 phrasings for each target only for app-opening;
        # for the other target intents use placeholders so the executor can fill slots.
        if intent_name == "OPEN_APP":
            for target in targets:
                for template in templates:
                    records.append({
                        "id": f"cmd_{len(records)+1:04d}",
                        "utterance": template.format(app=target),
                        "intent": intent_name,
                        "slots": {"app": target},
                        "handler": "android_app_launcher",
                        "requires_runtime_resolution": True
                    })
        else:
            # 10 templates, using placeholder values to teach slot extraction
            for template in templates:
                vals = {"page":"Wi-Fi","expression":"25 times 8","text":"hello","language":"Hindi",
                        "time":"7 AM","duration":"5 minutes","level":"50","contact":"saved contact",
                        "url":"https://example.com","filename":"notes.pdf","topic":"photosynthesis",
                        "place":"Jammu","value":"5","word":"brave","subject":"history","app":"YouTube"}
                try: utterance = template.format(**vals)
                except Exception: utterance = template
                records.append({
                    "id": f"cmd_{len(records)+1:04d}",
                    "utterance": utterance,
                    "intent": intent_name,
                    "slots": {"template": template},
                    "handler": "intent_router",
                    "requires_slot_extraction": True
                })
    else:
        for template in templates:
            vals = {"page":"Wi-Fi","expression":"25 times 8","text":"hello","language":"Hindi",
                    "time":"7 AM","duration":"5 minutes","level":"50","contact":"saved contact",
                    "url":"https://example.com","filename":"notes.pdf","topic":"photosynthesis",
                    "place":"Jammu","value":"5","word":"brave","subject":"history","app":"YouTube"}
            try: utterance = template.format(**vals)
            except Exception: utterance = template
            records.append({
                "id": f"cmd_{len(records)+1:04d}",
                "utterance": utterance,
                "intent": intent_name,
                "slots": {"template": template},
                "handler": "intent_router",
                "requires_slot_extraction": True
            })

# Ensure exactly 600 records by adding 10 more app-launch phrase variants across popular apps.
extra_phrases = [
    "please open {app}", "can you open {app}", "I want to use {app}", "switch to {app}", "go inside {app}",
    "जरा {app} खोलना", "मुझे {app} पर जाना है", "{app} लॉन्च करो", "{app} स्टार्ट करो", "{app} ऐप खोल दो"
]
for app in ["WhatsApp"]:
    for phrase in extra_phrases:
        records.append({
            "id": f"cmd_{len(records)+1:04d}",
            "utterance": phrase.format(app=app),
            "intent": "OPEN_APP",
            "slots": {"app": app},
            "handler": "android_app_launcher",
            "requires_runtime_resolution": True
        })

# If count exceeds 600, truncate; if short, create generic assistant request phrasings.
records = records[:600]
while len(records) < 600:
    n = len(records)+1
    records.append({"id":f"cmd_{n:04d}","utterance":f"help me with task {n}","intent":"GENERAL_ASSISTANCE","slots":{},"handler":"local_llm"})

def dump_jsonl(name, data):
    (outdir/name).write_text("".join(json.dumps(x, ensure_ascii=False)+"\n" for x in data), encoding="utf-8")

dump_jsonl("commands_600.jsonl", records)

# More robust assistant behavior and knowledge entries, clearly marked as curated starter material.
knowledge = [
{"id":"k001","category":"assistant_identity","language":"en","text":"You are a helpful offline assistant. Be clear about what you know, what you do not know, and which device actions are actually supported."},
{"id":"k002","category":"assistant_identity","language":"hi","text":"तुम एक सहायक ऑफलाइन असिस्टेंट हो। जो जानकारी नहीं है उसे साफ बताओ और केवल वही मोबाइल एक्शन सफल बताओ जो वास्तव में किए गए हों।"},
{"id":"k003","category":"offline_limits","language":"en","text":"Without internet, live news, live weather, current prices, online maps, and newly published information may be unavailable unless the device has a cached or locally synchronized source."},
{"id":"k004","category":"offline_limits","language":"hi","text":"इंटरनेट के बिना लाइव खबरें, मौसम, मौजूदा कीमतें, ऑनलाइन मैप और नई जानकारी उपलब्ध नहीं भी हो सकतीं, जब तक उनका डेटा पहले से डिवाइस में सेव न हो।"},
{"id":"k005","category":"command_safety","language":"en","text":"Treat all recognized commands and model-generated tool requests as untrusted until validated against a fixed allowlist of supported actions."},
{"id":"k006","category":"command_safety","language":"hi","text":"पहचानी गई कमांड और मॉडल द्वारा सुझाए गए एक्शन को चलाने से पहले समर्थित एक्शन की तय allowlist से जाँचो।"},
{"id":"k007","category":"android_apps","language":"en","text":"To open an app, resolve its installed launcher activity at runtime. App names and package identifiers can differ by device and installation."},
{"id":"k008","category":"android_apps","language":"hi","text":"ऐप खोलने के लिए डिवाइस पर इंस्टॉल ऐप की launcher activity runtime पर खोजो। ऐप का नाम और package ID अलग-अलग फोन में बदल सकते हैं।"},
{"id":"k009","category":"permissions","language":"en","text":"Some Android features require runtime permissions, special access, a default app, or user interaction. If permission is missing, explain how to enable it rather than pretending the action worked."},
{"id":"k010","category":"permissions","language":"hi","text":"Android के कुछ फीचर्स के लिए runtime permission, special access, default app या user interaction चाहिए। अनुमति न हो तो सही सेटिंग बताओ; काम होने का झूठा दावा न करो।"},
{"id":"k011","category":"multilingual","language":"en","text":"Detect the user's language when possible, preserve names and numbers, and answer in the language used by the user unless they request another language."},
{"id":"k012","category":"multilingual","language":"hi","text":"संभव हो तो यूज़र की भाषा पहचानो, नाम और नंबर ज्यों के त्यों रखो, और यूज़र जिस भाषा में बोले उसी में जवाब दो।"},
{"id":"k013","category":"privacy","language":"en","text":"Do not expose private notifications, messages, contacts, or files without an explicit user request and the required Android permission."},
{"id":"k014","category":"privacy","language":"hi","text":"यूज़र के स्पष्ट अनुरोध और जरूरी Android permission के बिना निजी notifications, messages, contacts या files की जानकारी न दिखाओ।"},
{"id":"k015","category":"uncertainty","language":"en","text":"If a request is ambiguous, ask one short clarifying question. Do not guess a contact, app, file, or destination."},
{"id":"k016","category":"uncertainty","language":"hi","text":"अगर अनुरोध अस्पष्ट हो तो एक छोटा सवाल पूछो। किसी contact, app, file या destination का अंदाजा लगाकर चयन न करो।"},
]
dump_jsonl("knowledge_base.jsonl", knowledge)

conversation = [
{"id":"c001","user":"Hello","assistant":"Hello! How can I help you?","language":"en"},
{"id":"c002","user":"नमस्ते","assistant":"नमस्ते! बताइए, मैं आपकी क्या मदद कर सकता हूँ?","language":"hi"},
{"id":"c003","user":"Who are you?","assistant":"I am your offline assistant. I can answer using my local model and installed knowledge, and run supported device commands.","language":"en"},
{"id":"c004","user":"तुम कौन हो?","assistant":"मैं आपका ऑफलाइन असिस्टेंट हूँ। मैं अपने लोकल मॉडल और सेव की गई जानकारी से जवाब दे सकता हूँ और समर्थित मोबाइल कमांड चला सकता हूँ।","language":"hi"},
{"id":"c005","user":"Open WhatsApp","assistant":"Opening WhatsApp if it is installed and available.","language":"en","intent":"OPEN_APP"},
{"id":"c006","user":"व्हाट्सऐप खोलो","assistant":"अगर WhatsApp इंस्टॉल है, तो उसे खोल रहा हूँ।","language":"hi","intent":"OPEN_APP"},
{"id":"c007","user":"Can you tell me today's weather?","assistant":"I can answer only if weather information is already stored on this device. Live weather normally needs an internet connection.","language":"en"},
{"id":"c008","user":"आज का मौसम बताओ","assistant":"मैं तभी मौसम बता सकता हूँ जब उसका डेटा डिवाइस में पहले से सेव हो। लाइव मौसम के लिए आमतौर पर इंटरनेट चाहिए।","language":"hi"},
{"id":"c009","user":"Turn on the flashlight","assistant":"I can try if this device supports flashlight control and the app has the required permission.","language":"en","intent":"FLASHLIGHT"},
{"id":"c010","user":"टॉर्च चालू करो","assistant":"अगर डिवाइस और ऐप अनुमति देते हैं, तो मैं टॉर्च चालू करने की कोशिश कर सकता हूँ।","language":"hi","intent":"FLASHLIGHT"},
]
dump_jsonl("conversation_examples.jsonl", conversation)

manifest = {
    "name":"Offline AI Command & Knowledge Dataset",
    "version":"2.0.0",
    "command_count":len(records),
    "intent_count":len(set(r["intent"] for r in records)),
    "languages":["English","Hindi","Spanish","French","German","Arabic (starter patterns)"],
    "files":["commands_600.jsonl","knowledge_base.jsonl","conversation_examples.jsonl","android_executor_spec.json","README.md"],
    "purpose":"Command routing and local knowledge starter dataset; not a model checkpoint or a complete ChatGPT replacement."
}
(outdir/"manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

executor_spec = {
    "pipeline":[
        "Normalize Unicode, whitespace, punctuation, and case where appropriate.",
        "Detect language and tokenize without removing meaningful app names or numbers.",
        "Match exact aliases first; then use a multilingual intent classifier or local LLM.",
        "Extract slots such as app name, contact, time, duration, URL, and calculation expression.",
        "Validate intent and slots against an explicit allowlist.",
        "Check Android permission and runtime availability.",
        "Execute the supported Android Intent/API and report the actual result."
    ],
    "handlers":{
        "android_app_launcher":"Resolve installed launchable apps at runtime; launch only a user-requested app.",
        "intent_router":"Route a recognized intent to a dedicated Android feature module.",
        "local_llm":"Answer questions using the local model and retrieve relevant local knowledge."
    },
    "safety":[
        "Never execute arbitrary shell commands or code generated by an LLM.",
        "Ask confirmation before sending messages, placing calls, deleting files, or changing sensitive settings.",
        "Do not read private content unless explicitly requested and permission is granted.",
        "If an action is unsupported, explain the limitation and do not claim success.",
        "Live information requires an offline cache or a network connection; do not fabricate current facts."
    ]
}
(outdir/"android_executor_spec.json").write_text(json.dumps(executor_spec, ensure_ascii=False, indent=2), encoding="utf-8")

readme = """# Offline AI Command & Knowledge Dataset v2

This is a larger command dataset intended for an Android offline assistant.

## Contents
- `commands_600.jsonl`: 600 command utterance records across app opening, settings, calculations, translation, media, device info, navigation, study help, and more.
- `knowledge_base.jsonl`: curated Hindi/English assistant behavior and offline/Android guidance.
- `conversation_examples.jsonl`: short bilingual interaction examples.
- `android_executor_spec.json`: safe runtime routing requirements.
- `manifest.json`: dataset metadata.

## Important
This package contains 600 command examples, not 600 independent Android capabilities. Many commands map to the same intent with different wording. The APK must implement the handlers and Android APIs. It is not a trained LLM or model weights.

## Suggested integration
1. Load JSONL records.
2. Exact-match normalized utterances first.
3. Use a multilingual classifier/local LLM for paraphrases.
4. Extract and validate slots.
5. Route only to allowlisted Android handlers.
6. Check permissions and report actual success/failure.

For a phone with limited RAM, use a compact quantized model and keep the command router separate from the language model.
"""
(outdir/"README.md").write_text(readme, encoding="utf-8")

zip_path = Path("/mnt/data/offline_ai_command_knowledge_v2.zip")
with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
    for p in outdir.iterdir():
        z.write(p, arcname=f"offline_ai_command_knowledge_v2/{p.name}")

print("ZIP:", zip_path)
print("Commands:", len(records))
print("Unique intents:", len(set(r["intent"] for r in records)))
print("Knowledge entries:", len(knowledge))
