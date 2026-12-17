# TypeMova phonetic test-word list (published)

Acceptance: 100% pass in automated tests on every push (Kotlin JUnit in CI;
Python mirror locally). Blueprint examples first — they must never regress.

## Kothon (Bangla)

| Type | Get |
|---|---|
| kemon | কেমন |
| acho | আছো |
| kmon | কেমন |
| korsi | করছি |
| golp | গল্প |
| shobd | শব্দ |
| ami | আমি |
| tumi | তুমি |
| bhalo | ভালো |
| bangla | বাংলা |
| amar | আমার |
| tomar | তোমার |
| tar | তার |
| ki | কি |
| na | না |
| rat | রাত |
| din | দিন |
| pani | পানি |
| khabar | খাবার |
| bhat | ভাত |
| machh | মাছ |
| maya | মায়া |
| hoy | হয় |
| onek | অনেক |
| iskul | ইস্কুল |
| khela | খেলা |
| jay | জায় |
| khay | খায় |
| valo | ভালো |
| rong | রং |
| kotha | কথা |
| dhaka | ঢাকা |
| bhasha | ভাষা |
| krishi | কৃষি |
| boi | বই |
| ekhon | এখন |
| dhonnobad | ধন্যবাদ |
| bondhu | বন্ধু |
| manush | মানুষ |
| bhalobasha | ভালোবাসা |
| bangladesh | বাংলাদেশ |
| somoy | সময় |
| please | please |
| thanks | thanks |
| coffee | coffee |
| plz | please |

## Hindi

| Type | Get |
|---|---|
| namaste | नमस्ते |
| kaise | कैसे |
| ho | हो |
| dhanyavaad | धन्यवाद |
| mera | मेरा |
| naam | नाम |
| hai | है |
| kya | क्या |
| shukriya | शुक्रिया |
| dost | दोस्त |
| pyaar | प्यार |
| dil | दिल |
| kitaab | किताब |
| paani | पानी |
| khana | खाना |
| ghar | घर |
| raat | रात |
| din | दिन |
| bahut | बहुत |
| accha | अच्छा |
| zindagi | ज़िंदगी |
| please | please |

## Sentences / digits

| Pack | Type | Get |
|---|---|---|
| kothon | kemon acho | কেমন আছো |
| kothon | ami bhalo achi please | আমি ভালো আছি please |
| kothon | 2026 | ২০২৬ |
| hindi | kaise ho | कैसे हो |
| hindi | mera naam | मेरा नाम |
| hindi | 2026 | २०२६ |

Plus: WYSIWYG commit==preview for every word above, candidate-alternate
check, and incremental per-keystroke session checks.
