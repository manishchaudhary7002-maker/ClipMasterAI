# ClipMaster AI — मोबाइल से APK बनाने की गाइड

## इस पैकेज में
- Android source project (Kotlin + Jetpack Compose)
- फोन से चुनी गई वीडियो को trim करके MP4 export करने वाला बेसिक फीचर
- GitHub Actions workflow: GitHub पर source डालने के बाद cloud में debug APK build करने का प्रयास

## मोबाइल से APK बनाने का तरीका
1. ZIP डाउनलोड करके फोन में extract करें।
2. GitHub account में sign in करें और नया खाली repository बनाएँ।
3. Extract किए हुए project के अंदर की सभी files और folders repository की root में upload करें। ZIP को अकेले upload न करें।
4. Repository में Actions tab खोलें और `Build ClipMaster AI APK` workflow चुनकर `Run workflow` दबाएँ (या main branch पर files upload करने के बाद automatic build देखें)।
5. Build सफल होने पर workflow run खोलें और `Artifacts` से `ClipMasterAI-debug-apk` डाउनलोड करें।
6. ZIP artifact extract करके `app-debug.apk` खोलें। Android की install warning को पढ़कर ही आगे बढ़ें।

GitHub Actions की free usage limits और account settings लागू हो सकती हैं। Cloud build का सफल होना guarantee नहीं है; error आए तो log साझा करें ताकि ठीक किया जा सके।

## अभी के फीचर्स
- वीडियो picker
- start/end समय चुनकर 1–90 सेकंड तक trim
- MP4 export
- Movies/ClipMasterAI में save
- ऐप अपना watermark नहीं जोड़ता

## अभी नहीं हैं
- YouTube से डाउनलोड
- AI highlight detection
- automatic hooks
- speech-to-text captions
- automatic 9:16 reframing

इन फीचर्स के लिए अलग implementation और device testing चाहिए। यह debug build होगा, Play Store release नहीं।
