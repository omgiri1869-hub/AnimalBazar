package `in`.animalbazar.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.razorpay.Checkout
import com.razorpay.PaymentResultListener
import org.json.JSONObject

class MainActivity : Activity(), PaymentResultListener {
    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private val FILE_CHOOSER_REQUEST_CODE = 1001
    private var currentPlanName: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Razorpay को प्री-लोड करें ताकि पेमेंट स्क्रीन तुरंत खुले
        Checkout.preload(applicationContext)

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true

        // HTML (index.html) से Razorpay पेमेंट शुरू करने के लिए ब्रिज
        webView.addJavascriptInterface(RazorpayBridge(), "AndroidRazorpay")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                return handleExternalLink(url)
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                return handleExternalLink(url)
            }
        }

        // फोटो अपलोड (Choose File) सपोर्ट
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                return try {
                    val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST_CODE)
                    true
                } catch (e: Exception) {
                    this@MainActivity.filePathCallback = null
                    Toast.makeText(this@MainActivity, "गैलरी खोलने में समस्या आई", Toast.LENGTH_SHORT).show()
                    false
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("https://omgiri1869-hub.github.io/AnimalBazar/app/src/main/assets/index.html")
    }

    // JavaScript इंटरफ़ेस क्लास
    inner class RazorpayBridge {
        @JavascriptInterface
        fun pay(amountInRupees: Int, planName: String, mobile: String) {
            runOnUiThread {
                startRazorpayPayment(amountInRupees, planName, mobile)
            }
        }
    }

    private fun startRazorpayPayment(amountInRupees: Int, planName: String, mobile: String) {
        currentPlanName = planName
        val checkout = Checkout()
        checkout.setKeyID("rzp_test_UIgoztgQbpN3Vg")

        try {
            val options = JSONObject()
            options.put("name", "Animal बाजार")
            options.put("description", planName)
            options.put("currency", "INR")
            options.put("amount", amountInRupees * 100) // रुपये को पैसे में बदलें (₹1 = 100)
            options.put("theme.color", "#1B6E3C")

            val prefill = JSONObject()
            if (mobile.isNotBlank()) {
                prefill.put("contact", mobile)
            }
            prefill.put("email", "customer@animalbazar.in")
            options.put("prefill", prefill)

            checkout.open(this@MainActivity, options)
        } catch (e: Exception) {
            Toast.makeText(this, "पेमेंट शुरू करने में समस्या आई: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // पेमेंट सफल होने पर
    override fun onPaymentSuccess(razorpayPaymentID: String?) {
        val safeId = razorpayPaymentID ?: ""
        Toast.makeText(this, "पेमेंट सफल! ID: $safeId", Toast.LENGTH_LONG).show()
        runOnUiThread {
            webView.evaluateJavascript(
                "if (typeof onRazorpaySuccess === 'function') { onRazorpaySuccess('$safeId', '$currentPlanName'); }",
                null
            )
        }
    }

    // पेमेंट फेल या कैंसल होने पर
    override fun onPaymentError(code: Int, response: String?) {
        Toast.makeText(this, "पेमेंट पूरा नहीं हुआ", Toast.LENGTH_SHORT).show()
        runOnUiThread {
            webView.evaluateJavascript(
                "if (typeof onRazorpayError === 'function') { onRazorpayError($code); }",
                null
            )
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            val results: Array<Uri>? = if (resultCode == RESULT_OK && data != null) {
                val dataString = data.dataString
                val clipData = data.clipData
                when {
                    clipData != null -> Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                    dataString != null -> arrayOf(Uri.parse(dataString))
                    else -> null
                }
            } else {
                null
            }
            filePathCallback?.onReceiveValue(results)
            filePathCallback = null
        }
    }

    private fun handleExternalLink(url: String): Boolean {
        return try {
            when {
                url.startsWith("tel:") -> {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse(url))
                    startActivity(intent)
                    true
                }
                url.startsWith("whatsapp:") ||
                    url.startsWith("https://wa.me/") ||
                    url.startsWith("https://api.whatsapp.com/") -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    startActivity(intent)
                    true
                }
                else -> false
            }
        } catch (e: Exception) {
            Toast.makeText(this, "ऐप खोलने में समस्या आई", Toast.LENGTH_SHORT).show()
            true
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (this::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
