package com.romanianguy.klover.data.diagnostics

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

// only a whole path segment that is a number (an id), not the 2 in "recently-added-v2"
private val NUMBER = Regex("""(?<=/)\d+(?=/|$)""")

// writes failed requests into the problem log: the method, the path with its numbers hidden, and the status or the kind
// of error. No host, query (that is where an API key can be) or body
class FailureNoter(private val log: ProblemLog) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val what = "${request.method} ${request.url.encodedPath.replace(NUMBER, "{n}")}"
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            if (!chain.call().isCanceled()) log.note("$what failed: ${e.javaClass.simpleName}")
            throw e
        }
        if (response.code >= 400) log.note("$what answered ${response.code}")
        return response
    }
}
