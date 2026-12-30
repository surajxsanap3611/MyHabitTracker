package com.personal.myhabit

import android.os.Bundle
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

data class Habit(val id:String, val name:String, val dates:List<String>, val weeklyTarget:Int=5)
data class Folder(val id:String, val name:String, val habits:List<Habit>, val weeklyTarget:Int=5)
data class Prefs(val theme:String="Dark", val accent:String="Green", val fontSize:Float=16f, val bold:Boolean=true)

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); setContent { HabitApp(this) } }
}
private fun streak(ds:List<String>):Int {
    val set=ds.toSet(); var d=LocalDate.now()
    if(d.toString() !in set) d=d.minusDays(1)
    var n=0; while(d.toString() in set){n++; d=d.minusDays(1)}; return n
}
private fun encode(fs:List<Folder>):String {
    val a=JSONArray()
    fs.forEach { f ->
        val hs=JSONArray()
        f.habits.forEach { h -> val ds=JSONArray(); h.dates.forEach(ds::put)
            hs.put(JSONObject().put("id",h.id).put("name",h.name).put("dates",ds).put("target",h.weeklyTarget))
        }
        a.put(JSONObject().put("id",f.id).put("name",f.name).put("target",f.weeklyTarget).put("habits",hs))
    }; return a.toString()
}
private fun decode(raw:String):List<Folder> = try {
    val a=JSONArray(raw); (0 until a.length()).map { i ->
        val f=a.getJSONObject(i); val hs=f.getJSONArray("habits")
        Folder(f.getString("id"),f.getString("name"),(0 until hs.length()).map { j ->
            val h=hs.getJSONObject(j); val ds=h.getJSONArray("dates")
            Habit(h.getString("id"),h.getString("name"),(0 until ds.length()).map { ds.getString(it) },h.optInt("target",5))
        },f.optInt("target",5))
    }
} catch(_:Exception){ emptyList() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HabitApp(ctx:Context) {
    val sp=remember { ctx.getSharedPreferences("my_habit_data",Context.MODE_PRIVATE) }
    var folders by remember { mutableStateOf(decode(sp.getString("folders","[]")!!)) }
    var theme by remember { mutableStateOf(sp.getString("theme","Dark")!!) }
    var accent by remember { mutableStateOf(sp.getString("accent","Green")!!) }
    var fontSize by remember { mutableFloatStateOf(sp.getFloat("fontSize",16f)) }
    var bold by remember { mutableStateOf(sp.getBoolean("bold",true)) }
    var page by remember { mutableIntStateOf(0) }
    var folderDialog by remember { mutableStateOf(false) }
    var habitDialog by remember { mutableStateOf(false) }
    var editFolder by remember { mutableStateOf<String?>(null) }
    var editHabit by remember { mutableStateOf<Pair<String,String>?>(null) }
    var name by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    val today=LocalDate.now().toString()
    val bg=if(theme=="Light") Color(0xFFF4F6F4) else if(theme=="Navy") Color(0xFF0D1526) else Color(0xFF090D0B)
    val panel=if(theme=="Light") Color.White else if(theme=="Navy") Color(0xFF17243B) else Color(0xFF151D18)
    val fg=if(theme=="Light") Color(0xFF172019) else Color.White
    val muted=if(theme=="Light") Color(0xFF68746C) else Color(0xFF9AA99F)
    val green=when(accent){"Blue"->Color(0xFF6B9BFF);"Purple"->Color(0xFFB18CFF);"Orange"->Color(0xFFFFA45B);"Pink"->Color(0xFFFF7FA8);else->Color(0xFF42D681)}
    fun persist(next:List<Folder>) { folders=next; sp.edit().putString("folders",encode(next)).apply() }
    fun persistPrefs() { sp.edit().putString("theme",theme).putString("accent",accent).putFloat("fontSize",fontSize).putBoolean("bold",bold).apply() }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(encode(folders).toByteArray()) } } catch(_:Exception){}
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) try { val raw=ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use{it.readText()}; persist(decode(raw)) } catch(_:Exception){}
    }
    MaterialTheme(colorScheme=if(theme=="Light") lightColorScheme(primary=green,background=bg,surface=panel) else darkColorScheme(primary=green,background=bg,surface=panel)) {
        Scaffold(containerColor=bg, bottomBar={
            NavigationBar(containerColor=panel) {
                listOf("Home","Skills","Calendar","Settings").forEachIndexed { i,s ->
                    NavigationBarItem(selected=page==i,onClick={page=i},icon={Icon(when(i){0->Icons.Default.Home;1->Icons.Default.Folder;2->Icons.Default.CalendarMonth;else->Icons.Default.Settings},null)},label={Text(s,fontSize=11.sp)},colors=NavigationBarItemDefaults.colors(selectedIconColor=green,selectedTextColor=green,indicatorColor=green.copy(alpha=.14f),unselectedTextColor=muted))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp)) {
                Spacer(Modifier.height(18.dp))
                when(page) {
                    0 -> {
                        Text("MY HABIT",color=green,fontWeight=FontWeight.Bold,letterSpacing=2.sp)
                        Text("Your growth, your pace.",fontSize=25.sp,fontWeight=FontWeight.Bold,color=fg,modifier=Modifier.padding(top=12.dp))
                        Text(today,color=muted,modifier=Modifier.padding(top=4.dp))
                        Spacer(Modifier.height(16.dp))
                        val hs=folders.flatMap{it.habits}; val done=hs.count{today in it.dates}
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Stat("TODAY","$done/${hs.size}","habits done",panel,green,Modifier.weight(1f))
                            Stat("SKILLS","${folders.size}","folders",panel,green,Modifier.weight(1f))
                        }
                        Text("TODAY'S HABITS",color=fg,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=22.dp,bottom=8.dp))
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            items(folders) { f -> f.habits.forEach { h ->
                                Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(14.dp)).clickable {
                                    val next=folders.map{ff->if(ff.id==f.id)ff.copy(habits=ff.habits.map{hh->if(hh.id==h.id)hh.copy(dates=if(today in hh.dates)hh.dates-today else hh.dates+today)else hh})else ff};persist(next)
                                }.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Checkbox(today in h.dates,{v->val next=folders.map{ff->if(ff.id==f.id)ff.copy(habits=ff.habits.map{hh->if(hh.id==h.id)hh.copy(dates=if(v)(hh.dates+today).distinct() else hh.dates-today)else hh})else ff};persist(next)},colors=CheckboxDefaults.colors(checkedColor=green))
                                    Column(Modifier.weight(1f)){Text(h.name,color=fg,fontWeight=FontWeight.SemiBold);Text(f.name,color=muted,fontSize=12.sp)}
                                    Text("🔥 ${streak(h.dates)}",color=green,fontWeight=FontWeight.Bold)
                                }
                            } }
                        }
                    }
                    1 -> {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            Text("MY SKILLS",fontSize=22.sp,fontWeight=FontWeight.Bold,color=fg)
                            FilledTonalButton(onClick={name="";editFolder=null;folderDialog=true}){Icon(Icons.Default.Add,null);Text("Folder")}
                        }
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=12.dp)) {
                            items(folders) { f ->
                                Column(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(16.dp)).padding(14.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f).clickable{selectedFolder=if(selectedFolder==f.id)null else f.id}) {
                                            Text(f.name,color=fg,fontSize=18.sp,fontWeight=FontWeight.Bold)
                                            Text("${f.habits.size} habits  •  🔥 ${f.habits.sumOf{streak(it.dates)}} total streak days",color=muted,fontSize=12.sp)
                                        }
                                        IconButton(onClick={name=f.name;editFolder=f.id;folderDialog=true}){Icon(Icons.Default.Edit,null,tint=green)}
                                        IconButton(onClick={persist(folders-f)}){Icon(Icons.Default.Delete,null,tint=muted)}
                                    }
                                    if(selectedFolder==f.id) {
                                        f.habits.forEach { h ->
                                            Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)){Text(h.name,color=fg);Text("🔥 ${streak(h.dates)} day streak • target ${h.weeklyTarget}/week",color=muted,fontSize=12.sp)}
                                                IconButton(onClick={name=h.name;editHabit=f.id to h.id;habitDialog=true}){Icon(Icons.Default.Edit,null,tint=green)}
                                                IconButton(onClick={persist(folders.map{ff->if(ff.id==f.id)ff.copy(habits=ff.habits.filterNot{it.id==h.id})else ff})}){Icon(Icons.Default.Delete,null,tint=muted)}
                                            }
                                        }
                                        TextButton(onClick={name="";editHabit=f.id to "";habitDialog=true}){Icon(Icons.Default.Add,null);Text("Add habit")}
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        Text("CALENDAR",fontSize=22.sp,fontWeight=FontWeight.Bold,color=fg)
                        Text("Recent completion history",color=muted)
                        LazyColumn { items(folders) { f ->
                            Text(f.name,color=green,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=14.dp))
                            f.habits.forEach { h ->
                                Text("${h.name}: ${h.dates.sorted().takeLast(10).joinToString(", ")}",color=fg,fontSize=13.sp,modifier=Modifier.padding(vertical=3.dp))
                            }
                        } }
                    }
                    3 -> {
                        Text("SETTINGS",fontSize=22.sp,fontWeight=FontWeight.Bold,color=fg)
                        Text("Personalize your app",color=muted)
                        Text("Theme",color=fg,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp))
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf("Dark","Light","Navy").forEach { Choice(it,theme==it,green){theme=it;persistPrefs()} } }
                        Text("Accent colour",color=fg,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp))
                        Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) { listOf("Green","Blue","Purple","Orange","Pink").forEach { c ->
                            val ccol=when(c){"Blue"->Color(0xFF6B9BFF);"Purple"->Color(0xFFB18CFF);"Orange"->Color(0xFFFFA45B);"Pink"->Color(0xFFFF7FA8);else->Color(0xFF42D681)}
                            Box(Modifier.size(34.dp).background(ccol,RoundedCornerShape(50)).border(if(accent==c)3.dp else 0.dp,fg,RoundedCornerShape(50)).clickable{accent=c;persistPrefs()})
                        } }
                        Text("Text size: ${fontSize.toInt()} sp",color=fg,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=18.dp))
                        Slider(value=fontSize,onValueChange={fontSize=it;persistPrefs()},valueRange=13f..22f)
                        Row(verticalAlignment=Alignment.CenterVertically) { Text("Bold text",color=fg,modifier=Modifier.weight(1f));Switch(bold,{bold=it;persistPrefs()}) }
                        Text("Storage & Backup",color=fg,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=20.dp))
                        Text("Your data is stored locally on this phone. Export a JSON backup to keep a copy.",color=muted,fontSize=13.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=8.dp)) {
                            Button(onClick={export.launch("my-habit-backup.json")}){Text("Export backup")}
                            OutlinedButton(onClick={import.launch(arrayOf("application/json"))}){Text("Restore backup")}
                        }
                    }
                }
            }
        }
        if(folderDialog) {
            AlertDialog(onDismissRequest={folderDialog=false},title={Text(if(editFolder==null)"New skill folder" else "Edit folder")},text={OutlinedTextField(name,{name=it},label={Text("Folder name")})},confirmButton={TextButton(onClick={
                if(name.isNotBlank()) { val next=if(editFolder==null)folders+Folder(UUID.randomUUID().toString(),name, emptyList()) else folders.map{if(it.id==editFolder)it.copy(name=name)else it};persist(next) };folderDialog=false
            }){Text("Save")}},dismissButton={TextButton(onClick={folderDialog=false}){Text("Cancel")}})
        }
        if(habitDialog) {
            AlertDialog(onDismissRequest={habitDialog=false},title={Text(if(editHabit?.second=="")"New habit" else "Edit habit")},text={OutlinedTextField(name,{name=it},label={Text("Habit name")})},confirmButton={TextButton(onClick={
                val pair=editHabit
                if(pair!=null && name.isNotBlank()) { val next=folders.map{f->if(f.id==pair.first)f.copy(habits=if(pair.second=="")f.habits+Habit(UUID.randomUUID().toString(),name,emptyList()) else f.habits.map{if(it.id==pair.second)it.copy(name=name)else it})else f};persist(next) };habitDialog=false
            }){Text("Save")}},dismissButton={TextButton(onClick={habitDialog=false}){Text("Cancel")}})
        }
    }
}
@Composable private fun Stat(label:String,value:String,sub:String,panel:Color,accent:Color,modifier:Modifier=Modifier) {
    Column(modifier.background(panel,RoundedCornerShape(15.dp)).padding(14.dp)) { Text(label,color=accent,fontSize=11.sp,fontWeight=FontWeight.Bold);Text(value,color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold);Text(sub,color=Color.LightGray,fontSize=12.sp) }
}
@Composable private fun Choice(label:String,selected:Boolean,accent:Color,onClick:()->Unit) {
    FilterChip(selected=selected,onClick=onClick,label={Text(label)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=accent.copy(alpha=.2f),selectedLabelColor=accent))
}
