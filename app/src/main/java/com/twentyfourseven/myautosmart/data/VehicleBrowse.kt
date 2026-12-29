package com.twentyfourseven.myautosmart.data

/** Groups an already make/model-sorted vehicle list for phone browsing. */
fun groupVehiclesByMake(vehicles: List<Vehicle>): List<Pair<String, List<Vehicle>>> {
    if (vehicles.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<Vehicle>>()
    for (v in vehicles) grouped.getOrPut(v.make) { mutableListOf() }.add(v)
    return grouped.map { it.key to it.value }
}
