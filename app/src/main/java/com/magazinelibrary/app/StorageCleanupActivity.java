package com.magazinelibrary.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Explicit management of app-owned unfinished outputs, including removed download tasks. */
public final class StorageCleanupActivity extends Activity {
    private static final int CHOOSE_FOLDER=61;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,Integer> borrowed=new LinkedHashMap<>();
    private List<PendingSave.Deferred> entries=Collections.emptyList();
    private TextView status,notice;
    private ListView list;
    private ProgressBar progress;
    private Entries adapter;
    private boolean busy,closing,activeForget;
    private int generation,pickerOldModes,anchorIndex,anchorTop,noticeMessage;
    private String pickerToken,pickerTree,activeToken,forgetToken,anchorToken,menuToken;
    private AlertDialog forgetDialog,menuDialog;

    @Override protected void attachBaseContext(Context base){super.attachBaseContext(LocaleHelper.wrap(base));}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){pickerToken=saved.getString("pickerToken");pickerTree=saved.getString("pickerTree");pickerOldModes=saved.getInt("pickerModes");activeToken=saved.getString("activeToken");forgetToken=saved.getString("forgetToken");anchorToken=saved.getString("anchorToken");anchorIndex=saved.getInt("anchorIndex");anchorTop=saved.getInt("anchorTop");Bundle modes=saved.getBundle("borrowed");if(modes!=null)for(String key:modes.keySet())borrowed.put(key,modes.getInt(key));}
        LinearLayout root=Ui.col(this);root.setBackgroundColor(Ui.BG);setContentView(root);Ui.edgeToEdge(this,root);
        LinearLayout header=Ui.row(this);Ui.pad(header,8,8);
        Button back=Ui.textButton(this,"",this::finish);back.setTag("cleanupBack");back.setContentDescription(getString(R.string.action_back));back.setTooltipText(getString(R.string.action_back));back.setMinWidth(Ui.dp(this,48));back.setMinimumWidth(Ui.dp(this,48));back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_previous,0,0,0);header.addView(back,new LinearLayout.LayoutParams(Ui.dp(this,48),-2));
        TextView title=Ui.heading(this,getString(R.string.cleanup_title),20);title.setAccessibilityHeading(true);Ui.pad(title,8,0);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        status=Ui.text(this,getString(R.string.cleanup_loading),12.5f,Ui.MUTED);status.setTag("cleanupStatus");status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.pad(status,16,6);root.addView(status);
        notice=Ui.text(this,"",13.5f,Ui.GREEN);notice.setTag("cleanupNotice");notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);Ui.pad(notice,16,6);notice.setVisibility(View.GONE);root.addView(notice);
        progress=new ProgressBar(this);progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);progress.getIndeterminateDrawable().setTint(Ui.ACCENT);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(Ui.dp(this,28),Ui.dp(this,28));p.gravity=Gravity.CENTER_HORIZONTAL;root.addView(progress,p);
        list=new ListView(this);list.setTag("cleanupList");list.setDivider(null);list.setClipToPadding(false);list.setVerticalScrollBarEnabled(false);list.setPadding(Ui.dp(this,14),Ui.dp(this,4),Ui.dp(this,14),Ui.dp(this,16));adapter=new Entries();list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        if(saved!=null){activeForget=saved.getBoolean("activeForget");menuToken=saved.getString("menuToken");noticeMessage=saved.getInt("noticeMessage");if(noticeMessage!=0)show(noticeMessage);}
        if(activeToken!=null)clean(activeToken,activeForget);else refresh();
    }
    @Override protected void onResume(){super.onResume();if(!busy)refresh();}
    private void remember(){if(entries.isEmpty()||list.getChildCount()==0)return;anchorIndex=list.getFirstVisiblePosition();if(anchorIndex<entries.size())anchorToken=entries.get(anchorIndex).token;anchorTop=list.getChildAt(0).getTop();}
    private void apply(List<PendingSave.Deferred> updated){
        entries=updated;busy=false;progress.setVisibility(View.GONE);status.setText(getString(entries.isEmpty()?R.string.cleanup_empty:R.string.cleanup_count,entries.size()));adapter.notifyDataSetChanged();
        int selected=Math.min(anchorIndex,Math.max(0,entries.size()-1));for(int n=0;n<entries.size();n++)if(entries.get(n).token.equals(anchorToken)){selected=n;break;}if(!entries.isEmpty())list.setSelectionFromTop(selected,anchorTop);
        if(forgetToken!=null){String token=forgetToken;forgetToken=null;for(PendingSave.Deferred entry:entries)if(token.equals(entry.token)){forget(entry);break;}}
        else if(menuToken!=null){String token=menuToken;menuToken=null;for(PendingSave.Deferred entry:entries)if(token.equals(entry.token)){more(entry);break;}}
    }
    private void refresh(){
        remember();busy=true;int token=++generation;progress.setVisibility(View.VISIBLE);status.setText(R.string.cleanup_loading);adapter.notifyDataSetChanged();
        worker.execute(()->{List<PendingSave.Deferred> updated=PendingSave.deferred(getApplicationContext());main.post(()->{if(!closing&&token==generation)apply(updated);});});
    }
    private int persistedModes(Uri tree){int flags=0;for(android.content.UriPermission p:getContentResolver().getPersistedUriPermissions())if(p.getUri().equals(tree)){if(p.isReadPermission())flags|=Intent.FLAG_GRANT_READ_URI_PERMISSION;if(p.isWritePermission())flags|=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;}return flags;}
    private void authorize(PendingSave.Deferred entry){
        try{
            notice.setVisibility(View.GONE);noticeMessage=0;
            Uri tree=Uri.parse(entry.tree);if(!DocumentsContract.isTreeUri(tree))throw new IllegalArgumentException();
            pickerToken=entry.token;pickerTree=tree.toString();pickerOldModes=persistedModes(tree);
            Intent request=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            request.putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree)));startActivityForResult(request,CHOOSE_FOLDER);
        }catch(ActivityNotFoundException unavailable){pickerToken=null;show(R.string.cleanup_no_picker);}
        catch(Exception invalid){pickerToken=null;show(R.string.cleanup_unavailable);}
    }
    static boolean sameTree(String expected,Uri selected){
        try{return selected!=null&&"content".equals(selected.getScheme())&&DocumentsContract.isTreeUri(selected)
                &&Objects.equals(Uri.parse(expected).getAuthority(),selected.getAuthority())
                &&Objects.equals(DocumentsContract.getTreeDocumentId(Uri.parse(expected)),DocumentsContract.getTreeDocumentId(selected))
                &&DocumentsContract.buildTreeDocumentUri(selected.getAuthority(),DocumentsContract.getTreeDocumentId(selected)).equals(selected);}
        catch(Exception invalid){return false;}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=CHOOSE_FOLDER)return;
        String token=pickerToken,tree=pickerTree;pickerToken=null;pickerTree=null;
        if(result!=RESULT_OK||data==null||token==null){refresh();return;}
        Uri selected=data.getData();int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(!sameTree(tree,selected)||(flags&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0){Log.w("StorageCleanup","Folder authorization did not match the pending request");show(R.string.cleanup_wrong_folder);refresh();return;}
        try{
            int modes=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;if((flags&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)modes|=Intent.FLAG_GRANT_READ_URI_PERMISSION;
            getContentResolver().takePersistableUriPermission(selected,modes);int added=modes&~pickerOldModes;if(added!=0)borrowed.merge(selected.toString(),added,(a,b)->a|b);clean(token,false);
        }catch(SecurityException denied){Log.w("StorageCleanup","Folder authorization was unavailable");show(R.string.cleanup_failed);refresh();}
    }
    private void show(int message){noticeMessage=message;notice.setText(message);notice.setVisibility(View.VISIBLE);}
    private void clean(String token,boolean forget){
        remember();busy=true;activeToken=token;activeForget=forget;noticeMessage=0;notice.setVisibility(View.GONE);int version=++generation;progress.setVisibility(View.VISIBLE);status.setText(R.string.cleanup_working);adapter.notifyDataSetChanged();Map<String,Integer> grants=new LinkedHashMap<>(borrowed);
        worker.execute(()->{
            PendingSave.Cleanup result=null;boolean failed=false;try{result=PendingSave.cleanup(getApplicationContext(),token,forget);}catch(Exception error){failed=true;}
            ArrayList<String> released=new ArrayList<>();for(Map.Entry<String,Integer> grant:grants.entrySet())if(!PendingSave.usesTree(getApplicationContext(),grant.getKey()))try{getContentResolver().releasePersistableUriPermission(Uri.parse(grant.getKey()),grant.getValue());released.add(grant.getKey());}catch(SecurityException ignored){}
            List<PendingSave.Deferred> updated=PendingSave.deferred(getApplicationContext());PendingSave.Cleanup outcome=result;boolean error=failed;
            sendBroadcast(new Intent(DownloadService.EVENT).setPackage(getPackageName()).putExtra("cleanupChanged",true));
            main.post(()->{if(closing||version!=generation)return;activeToken=null;for(String tree:released)borrowed.remove(tree);show(error?R.string.cleanup_failed:outcome==PendingSave.Cleanup.PRESERVED?R.string.cleanup_preserved:R.string.cleanup_removed);apply(updated);});
        });
    }
    private void forget(PendingSave.Deferred entry){
        forgetToken=entry.token;forgetDialog=Ui.dialog(this).setTitle(R.string.cleanup_forget).setMessage(name(entry)+"\n\n"+folder(entry)+"\n\n"+getString(R.string.cleanup_forget_message))
                .setPositiveButton(R.string.downloads_remove_action,(d,w)->{forgetToken=null;clean(entry.token,true);}).setNegativeButton(R.string.action_cancel,(d,w)->forgetToken=null).create();
        forgetDialog.setOnCancelListener(d->forgetToken=null);forgetDialog.setOnDismissListener(d->forgetDialog=null);forgetDialog.show();
    }
    private void more(PendingSave.Deferred entry){
        menuToken=entry.token;menuDialog=Ui.dialog(this).setTitle(name(entry)).setItems(new String[]{getString(R.string.cleanup_forget)},(d,w)->{menuToken=null;forget(entry);}).setNegativeButton(R.string.action_close,null).create();
        menuDialog.setOnDismissListener(d->{menuDialog=null;if(!closing)menuToken=null;});menuDialog.show();
    }
    private String name(PendingSave.Deferred entry){return entry.name.isEmpty()?getString(R.string.cleanup_title):entry.name;}
    private String folder(PendingSave.Deferred entry){try{if(entry.tree.isEmpty())return getString(R.string.downloads_location_default);String id=DocumentsContract.getTreeDocumentId(Uri.parse(entry.tree));if(id.startsWith("primary:"))return id.substring(8);}catch(Exception ignored){}return getString(R.string.downloads_location_selected);}
    private final class Entries extends BaseAdapter {
        public int getCount(){return Math.max(1,entries.size());}public Object getItem(int position){return entries.isEmpty()?null:entries.get(position);}public long getItemId(int position){return position;}
        public boolean areAllItemsEnabled(){return false;}public boolean isEnabled(int position){return false;}
        public View getView(int position,View old,android.view.ViewGroup parent){
            if(entries.isEmpty()){TextView empty=Ui.text(StorageCleanupActivity.this,getString(R.string.cleanup_empty_note),15,Ui.MUTED);Ui.pad(empty,12,24);return empty;}
            PendingSave.Deferred entry=entries.get(position);LinearLayout card=Ui.col(StorageCleanupActivity.this);Ui.pad(card,16,14);card.setBackground(Ui.surface(Ui.CARD,Ui.dp(StorageCleanupActivity.this,16)));Ui.clipRounded(card,16);card.setTag("cleanupEntry:"+entry.token);
            TextView title=Ui.heading(StorageCleanupActivity.this,name(entry),16);title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setAccessibilityHeading(true);card.addView(title);TextView location=Ui.text(StorageCleanupActivity.this,folder(entry),12,Ui.MUTED);card.addView(location);
            TextView state=Ui.text(StorageCleanupActivity.this,getString(!entry.valid?R.string.cleanup_unknown:entry.referenced?R.string.cleanup_in_library:entry.writable?R.string.cleanup_available:R.string.cleanup_locked),13,entry.referenced||entry.writable?Ui.GREEN:Ui.MUTED);Ui.pad(state,0,8);card.addView(state);
            LinearLayout actions=Ui.row(StorageCleanupActivity.this);String label=getString(!entry.valid||entry.referenced?R.string.cleanup_forget:entry.writable?R.string.cleanup_remove:R.string.cleanup_authorize);
            Button action=Ui.primaryButton(StorageCleanupActivity.this,label,()->{if(!entry.valid||entry.referenced)forget(entry);else if(entry.writable)clean(entry.token,false);else authorize(entry);});action.setTag("cleanupAction:"+entry.token);action.setSingleLine(false);action.setMaxLines(3);action.setContentDescription(getString(R.string.cleanup_action_for,label,name(entry)));action.setEnabled(!busy);actions.addView(action,new LinearLayout.LayoutParams(0,-2,1));
            Button more=Ui.textButton(StorageCleanupActivity.this,"⋮",()->more(entry));more.setTag("cleanupMore:"+entry.token);more.setContentDescription(getString(R.string.cleanup_more_for,name(entry)));more.setMinWidth(Ui.dp(StorageCleanupActivity.this,48));more.setMinimumWidth(Ui.dp(StorageCleanupActivity.this,48));more.setEnabled(!busy);actions.addView(more,new LinearLayout.LayoutParams(Ui.dp(StorageCleanupActivity.this,48),-2));card.addView(actions);
            LinearLayout wrapper=Ui.col(StorageCleanupActivity.this);wrapper.addView(card);Ui.space(wrapper,8);return wrapper;
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);remember();out.putString("pickerToken",pickerToken);out.putString("pickerTree",pickerTree);out.putInt("pickerModes",pickerOldModes);out.putString("activeToken",activeToken);out.putBoolean("activeForget",activeForget);out.putInt("noticeMessage",noticeMessage);out.putString("forgetToken",forgetToken);out.putString("menuToken",menuToken);out.putString("anchorToken",anchorToken);out.putInt("anchorIndex",anchorIndex);out.putInt("anchorTop",anchorTop);Bundle modes=new Bundle();for(Map.Entry<String,Integer> entry:borrowed.entrySet())modes.putInt(entry.getKey(),entry.getValue());out.putBundle("borrowed",modes);}
    @Override protected void onDestroy(){closing=true;if(forgetDialog!=null)forgetDialog.dismiss();if(menuDialog!=null)menuDialog.dismiss();worker.shutdown();main.removeCallbacksAndMessages(null);super.onDestroy();}
}
