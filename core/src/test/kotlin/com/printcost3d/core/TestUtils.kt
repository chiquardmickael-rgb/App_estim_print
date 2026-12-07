package com.printcost3d.core

import java.io.File
import java.io.InputStream

object TestUtils {
    fun resource(name: String): InputStream =
        requireNotNull(javaClass.classLoader.getResourceAsStream(name)) { "Ressource manquante : $name" }

    fun size(name: String): Long = File(requireNotNull(javaClass.classLoader.getResource(name)).toURI()).length()
}
