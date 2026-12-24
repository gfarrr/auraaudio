package com.example.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

data class CustomFolder(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val isUri: Boolean
)

class CustomFolderManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("aura_custom_folders", Context.MODE_PRIVATE)

    fun getCustomFolders(): List<CustomFolder> {
        val jsonString = prefs.getString("custom_folders_list", null) ?: return emptyList()
        val list = mutableListOf<CustomFolder>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    CustomFolder(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        pathOrUri = obj.getString("pathOrUri"),
                        isUri = obj.getBoolean("isUri")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("CustomFolderManager", "Error parsing custom folders json", e)
        }
        return list
    }

    fun addCustomFolderPath(path: String) {
        val current = getCustomFolders().toMutableList()
        val folderName = path.trimEnd('/').substringAfterLast('/')
        val name = if (folderName.isBlank()) path else folderName

        if (current.none { it.pathOrUri.equals(path, ignoreCase = true) }) {
            current.add(
                CustomFolder(
                    id = "path_${System.currentTimeMillis()}",
                    name = name,
                    pathOrUri = path,
                    isUri = false
                )
            )
            saveList(current)
        }
    }

    fun addCustomFolderUri(uri: Uri): String? {
        val uriString = uri.toString()
        val current = getCustomFolders().toMutableList()

        Log.d("CustomFolderManager", "Adding custom folder URI: $uriString")

        try {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            Log.d("CustomFolderManager", "Successfully took persistable URI permission for $uriString with READ+WRITE flags")
        } catch (e: Exception) {
            Log.w("CustomFolderManager", "Could not take persistable uri permission with READ+WRITE: ${e.message}. Trying READ only...")
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                Log.d("CustomFolderManager", "Successfully took persistable URI permission for $uriString with READ flag")
            } catch (e2: Exception) {
                Log.e("CustomFolderManager", "Failed to take persistable URI permission entirely for $uriString", e2)
            }
        }

        // Derive user-friendly name from Uri
        var name = try {
            val decoded = Uri.decode(uri.toString())
            when {
                decoded.contains(":") -> decoded.substringAfterLast(":")
                decoded.contains("/") -> decoded.substringAfterLast("/")
                else -> uri.lastPathSegment ?: "Folder Kustom"
            }
        } catch (e: Exception) {
            uri.lastPathSegment ?: "Folder Kustom"
        }

        if (name.isBlank()) name = "Folder ${current.size + 1}"

        if (current.none { it.pathOrUri == uriString }) {
            current.add(
                CustomFolder(
                    id = "uri_${System.currentTimeMillis()}",
                    name = name,
                    pathOrUri = uriString,
                    isUri = true
                )
            )
            saveList(current)
            return name
        }
        return null
    }

    fun removeCustomFolder(id: String) {
        val current = getCustomFolders().toMutableList()
        val item = current.find { it.id == id }
        if (item != null) {
            current.remove(item)
            saveList(current)
            if (item.isUri) {
                try {
                    context.contentResolver.releasePersistableUriPermission(
                        Uri.parse(item.pathOrUri),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    Log.w("CustomFolderManager", "Could not release uri permission: ${e.message}")
                }
            }
        }
    }

    private fun saveList(list: List<CustomFolder>) {
        val jsonArray = JSONArray()
        for (item in list) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("name", item.name)
            obj.put("pathOrUri", item.pathOrUri)
            obj.put("isUri", item.isUri)
            jsonArray.put(obj)
        }
        prefs.edit().putString("custom_folders_list", jsonArray.toString()).commit()
    }
}
