package com.liveffku.app

class StreamService : android.app.Service(), com.pedro.common.ConnectChecker {
  private var liveObj: com.pedro.library.generic.GenericStream? = null
  override fun onBind(i: android.content.Intent?) = null
}
