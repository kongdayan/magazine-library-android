package com.magazinelibrary.app;

import android.content.*;
import android.database.Cursor;
import android.os.Bundle;
import org.json.*;
import java.io.*;
import java.util.*;

/** Private, reversible preference checkpoint for ordinary-app process tests; never launches UI. */
final class UiStateCheckpoint {
    private static String records(Context context)throws Exception {
        java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");
        try(Cursor cursor=Store.get(context).getReadableDatabase().query("items",null,null,null,null,null,"id")){
            while(cursor.moveToNext())for(int n=0;n<cursor.getColumnCount();n++)hash.update((cursor.getColumnName(n)+":"+(cursor.isNull(n)?"<null>":cursor.getString(n))+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return android.util.Base64.encodeToString(hash.digest(),android.util.Base64.NO_WRAP);
    }
    static JSONObject run(Context context,Bundle args)throws Exception {
        String id=args.getString("checkpointId","");if(!id.matches("[A-Za-z0-9-]{1,64}"))throw new IOException("Invalid checkpoint id");
        File file=new File(context.getFilesDir(),"verification-ui-"+id+".json");SharedPreferences prefs=context.getSharedPreferences("settings",0);
        boolean restore="uiRestore".equals(args.getString("mode"));
        if(!restore){
            if(file.exists())throw new IOException("Checkpoint already exists");
            JSONObject values=new JSONObject();
            for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
                Object value=entry.getValue();String type=value instanceof String?"string":value instanceof Boolean?"boolean":value instanceof Integer?"int":value instanceof Long?"long":value instanceof Float?"float":value instanceof Set<?>?"set":"unsupported";
                if(type.equals("unsupported"))throw new IOException("Unsupported preference type");
                if(value instanceof Set<?> set)value=new JSONArray(new ArrayList<>(set));
                values.put(entry.getKey(),new JSONObject().put("type",type).put("value",value));
            }
            JSONObject state=new JSONObject().put("package",context.getPackageName()).put("records",records(context)).put("values",values);
            try(FileWriter out=new FileWriter(file)){out.write(state.toString());}
        } else {
            if(!file.exists())throw new IOException("No matching private checkpoint");StringBuilder source=new StringBuilder();
            try(FileReader in=new FileReader(file)){char[] chars=new char[4096];int count;while((count=in.read(chars))!=-1)source.append(chars,0,count);}
            JSONObject state=new JSONObject(source.toString());
            if(!context.getPackageName().equals(state.getString("package"))||!records(context).equals(state.getString("records")))throw new IOException("Library changed; checkpoint retained for review");
            SharedPreferences.Editor edit=prefs.edit().clear();JSONObject values=state.getJSONObject("values");
            for(Iterator<String> keys=values.keys();keys.hasNext();){String key=keys.next();JSONObject value=values.getJSONObject(key);switch(value.getString("type")){
                case "string"->edit.putString(key,value.getString("value"));case "boolean"->edit.putBoolean(key,value.getBoolean("value"));case "int"->edit.putInt(key,value.getInt("value"));case "long"->edit.putLong(key,value.getLong("value"));case "float"->edit.putFloat(key,(float)value.getDouble("value"));case "set"->{Set<String> set=new HashSet<>();JSONArray list=value.getJSONArray("value");for(int n=0;n<list.length();n++)set.add(list.getString(n));edit.putStringSet(key,set);}default->throw new IOException("Unsupported checkpoint value");
            }}
            if(!edit.commit())throw new IOException("Preference restore did not commit");
            if(!file.delete())throw new IOException("Private checkpoint cleanup failed");
        }
        return new JSONObject().put("success",true).put("mode",args.getString("mode")).put("checkpointId",id).put("noActivityLaunched",true).put("privateCheckpointPresent",file.exists());
    }
}
