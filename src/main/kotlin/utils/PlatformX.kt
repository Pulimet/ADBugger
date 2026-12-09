package utils

 object PlatformX {
     val isWindows = System.getProperty("os.name").startsWith("Windows")
     val isMac = System.getProperty("os.name").startsWith("Mac")
 }