package com.example.services

import com.example.config.TmdbConfig
import com.example.models.GenresResponse
import com.example.models.MovieDetail
import com.example.models.SeasonDetail
import com.example.models.TmdbPagedResponse
import com.example.models.TvDetail
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface TmdbApiService {
    @GET("trending/{mediaType}/week")
    suspend fun getTrending(
        @Path("mediaType") mediaType: String = "all",
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("movie/popular")
    suspend fun getPopularMovies(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("trending/tv/week")
    suspend fun getTrendingTv(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("tv/on_the_air")
    suspend fun getOnTheAirTv(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("tv/popular")
    suspend fun getPopularTv(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("tv/top_rated")
    suspend fun getTopRatedTv(@Query("page") page: Int = 1): TmdbPagedResponse

    @GET("discover/movie")
    suspend fun discoverMoviesByGenre(
        @Query("with_genres") genreId: Int,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("discover/tv")
    suspend fun discoverTvByGenre(
        @Query("with_genres") genreId: Int,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("genre/movie/list")
    suspend fun getMovieGenres(): GenresResponse

    @GET("genre/tv/list")
    suspend fun getTvGenres(): GenresResponse

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("search/tv")
    suspend fun searchTv(
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("page") page: Int = 1
    ): TmdbPagedResponse

    @GET("movie/{movieId}")
    suspend fun getMovieDetail(
        @Path("movieId") movieId: Int,
        @Query("append_to_response") append: String = "credits,videos,external_ids"
    ): MovieDetail

    @GET("tv/{tvId}")
    suspend fun getTvDetail(
        @Path("tvId") tvId: Int,
        @Query("append_to_response") append: String = "credits,videos,external_ids"
    ): TvDetail

    @GET("tv/{tvId}/season/{seasonNumber}")
    suspend fun getSeasonDetail(
        @Path("tvId") tvId: Int,
        @Path("seasonNumber") seasonNumber: Int
    ): SeasonDetail
}

object TmdbApiClient {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val apiKeyInterceptor = Interceptor { chain ->
            val original = chain.request()
            val originalUrl = original.url
            val newUrl = originalUrl.newBuilder()
                .addQueryParameter("api_key", TmdbConfig.apiKey)
                .addQueryParameter("language", "en-US")
                .build()
            val newRequest = original.newBuilder().url(newUrl).build()
            chain.proceed(newRequest)
        }

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        OkHttpClient.Builder()
            .addInterceptor(apiKeyInterceptor)
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val service: TmdbApiService by lazy {
        Retrofit.Builder()
            .baseUrl(TmdbConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TmdbApiService::class.java)
    }
}
