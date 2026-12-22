# ClipMaster AI — Android Version 1.0

## इस वर्जन में क्या काम करता है?
- Android document picker से फोन की वीडियो चुनना।
- शुरुआत और अंत का समय सेकंड में देना।
- Jetpack Media3 Transformer से MP4 क्लिप export करना।
- Android MediaStore में `Movies/ClipMasterAI` फ़ोल्डर में सेव करना।
- कोई ऐप वॉटरमार्क नहीं जोड़ा जाता।

## अभी क्या शामिल नहीं है?
- YouTube लिंक से डाउनलोडिंग (लिंक केवल भविष्य के फीचर के लिए है; सीधे डाउनलोडिंग शामिल नहीं)।
- AI से अपने आप highlights ढूँढना।
- Auto captions / hooks।
- Smart 9:16 crop/reframe।
ये अगले विकास चरण हैं।

## Build कैसे करें
1. कंप्यूटर पर Android Studio (Hedgehog या नया) और JDK 17 इंस्टॉल करें।
2. Android Studio में `Open` चुनकर इस प्रोजेक्ट का फ़ोल्डर खोलें।
3. Gradle sync पूरा होने दें।
4. Android फोन में Developer options और USB debugging सक्षम करके फोन कनेक्ट करें।
5. Run दबाएँ। APK के लिए Build > Build APK(s) चुनें।

## ज़रूरी
- पहली बार Gradle dependencies डाउनलोड करने के लिए इंटरनेट चाहिए।
- वीडियो प्रोसेसिंग फोन पर होती है; लंबी/हाई-रिज़ॉल्यूशन वीडियो में समय और स्टोरेज लग सकता है।
- केवल अपनी या उपयोग की अनुमति वाली वीडियो एडिट करें।
- यह source project है, पहले से compiled APK नहीं।
