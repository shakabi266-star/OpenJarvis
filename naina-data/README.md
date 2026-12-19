# naina-data

Training data for Naina's offline phone-control model.

## Files
- `build_training_set.py` - makes `naina_commands_train.jsonl` / `naina_commands_val.jsonl`.
  Every record is `utterance -> {"say", "actions", "done"}`, the exact JSON the app's brain answers with.
  Action names and fields match `PhoneController.kt`; the script refuses to write any action the app cannot run.
  Slot values (app, person, time, message ...) are really filled in. About 890 records so far.
- `user_pack_v2/` - the dataset the owner brought from another AI tool (script + the 600-row output).
  Kept as received. See the notes below before training on it.

## Notes on `user_pack_v2`
Ran as-is, it gives 600 rows, but:
- 80 rows are filler ("help me with task N", intent GENERAL_ASSISTANCE) added to reach 600. Drop them.
- Only the 210 OPEN_APP rows carry a real slot value. For the other intents the slots are the template text
  and placeholders such as "saved contact" or "https://example.com", so a model cannot learn slot extraction from them.
- 33 distinct intents, not 60. Some (translate, weather, explain, study help) need an answer written by an LLM, not a phone action.
- It includes Spanish / French / German / Arabic rows; Naina listens in Hindi or English only.
- Labels are intent names, not the app's action JSON.
`build_training_set.py` covers the same phone-control ideas in the app's format.
The knowledge base / conversation files in the pack are fine as style examples for the answering model.

## Not covered yet (the app cannot do these today)
brightness, media play/pause, notes, reading notifications or files, translate, weather, calculator.

## Privacy
This repository is public. Do not add real phone numbers, addresses or private messages.
Use relationship words ("mummy", "office") instead of real contacts.

## Use
    python3 build_training_set.py
