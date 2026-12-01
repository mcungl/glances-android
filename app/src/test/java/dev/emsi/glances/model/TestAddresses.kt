package dev.emsi.glances.model

fun address(url: String): ServerAddress = (ServerAddress.parse(url) as AddressResult.Valid).address
