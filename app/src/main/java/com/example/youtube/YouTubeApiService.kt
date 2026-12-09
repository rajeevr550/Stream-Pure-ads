package com.example.youtube

import retrofit2.http.GET
import retrofit2.http.Query

interface YouTubeDataApiService {

    @GET("youtube/v3/search")
    suspend fun searchVideos(
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("videoEmbeddable") videoEmbeddable: String = "true",
        @Query("maxResults") maxResults: Int = 18,
        @Query("q") query: String,
        @Query("key") apiKey: String
    ): YouTubeSearchResponse

    @GET("youtube/v3/videos")
    suspend fun getPopularVideos(
        @Query("part") part: String = "snippet,contentDetails,statistics",
        @Query("chart") chart: String = "mostPopular",
        @Query("maxResults") maxResults: Int = 18,
        @Query("videoCategoryId") videoCategoryId: String? = null,
        @Query("key") apiKey: String
    ): YouTubeVideosResponse

    @GET("youtube/v3/videos")
    suspend fun getVideosByIds(
        @Query("part") part: String = "snippet,contentDetails,statistics",
        @Query("id") ids: String,
        @Query("key") apiKey: String
    ): YouTubeVideosResponse
}

interface YouTubeOEmbedApiService {
    @GET("oembed")
    suspend fun fetchOEmbed(
        @Query("url") watchUrl: String,
        @Query("format") format: String = "json"
    ): YouTubeOEmbedResponse
}
