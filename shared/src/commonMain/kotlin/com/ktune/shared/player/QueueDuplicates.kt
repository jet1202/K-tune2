package com.ktune.shared.player

/**
 * 再生キューの中で、同じ曲が2回目以降に出てくる位置（小さい順）。
 * 再生中の曲（[currentIndex]）は必ず残し、ほかの同じ曲のほうを消す。それ以外は先に出てくるほうを残す。
 */
fun duplicateIndices(videoIds: List<String>, currentIndex: Int): List<Int> {
    val currentId = videoIds.getOrNull(currentIndex)
    val seen = HashSet<String>()
    if (currentId != null) seen += currentId
    return videoIds.indices.filter { i -> i != currentIndex && !seen.add(videoIds[i]) }
}
