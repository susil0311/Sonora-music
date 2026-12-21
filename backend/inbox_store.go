package main

import (
 "database/sql"
 "context"
 "encoding/json"
 "os"
 "strconv"
 "time"
 "github.com/lib/pq"
)

var inboxDB *sql.DB
func inboxRetention() int {
 v,_:=strconv.Atoi(os.Getenv("SONORA_INBOX_HISTORY"))
 if v<1 || v>500 {return 100}
 return v
}

// Called under socialLock. Only the two relevant users and one thread are loaded.
func inboxLoad(file,name,peer,pair string, d *socialData)(*sql.Tx,error){
 url:=os.Getenv("SONORA_INBOX_DATABASE_URL")
 if url=="" {
  raw,e:=os.ReadFile(file)
  if os.IsNotExist(e){return nil,nil}
  if e!=nil{return nil,e}
  return nil,json.Unmarshal(raw,d)
 }
 if inboxDB==nil {
  db,e:=sql.Open("postgres",url)
  if e!=nil{return nil,e}
  db.SetMaxOpenConns(8);db.SetMaxIdleConns(2);db.SetConnMaxIdleTime(5*time.Minute)
  ctx,cancel:=context.WithTimeout(context.Background(),8*time.Second);defer cancel()
  if _,e=db.ExecContext(ctx,"CREATE TABLE IF NOT EXISTS sonora_inbox (id text PRIMARY KEY, value jsonb NOT NULL)");e!=nil{db.Close();return nil,e}
  if source:=os.Getenv("SONORA_INBOX_IMPORT");source!=""{
   if e=inboxImport(db,source);e!=nil{db.Close();return nil,e}
  }
  inboxDB=db
 }
 tx,e:=inboxDB.Begin()
 if e!=nil{return nil,e}
 fail:=func(e error)(*sql.Tx,error){tx.Rollback();return nil,e}
 if _,e=tx.Exec("SET LOCAL statement_timeout = 5000");e!=nil{return fail(e)}
 if _,e=tx.Exec("SELECT pg_advisory_xact_lock(45120977)");e!=nil{return fail(e)}
 rows,e:=tx.Query("SELECT id,value FROM sonora_inbox WHERE id IN ($1,$2,$3)", "u/"+name,"u/"+peer,"m/"+pair)
 if e!=nil{return fail(e)}
 defer rows.Close()
 for rows.Next(){
  var id string
  var raw []byte
  if e=rows.Scan(&id,&raw);e!=nil{return fail(e)}
  if id=="m/"+pair {
   var letters []socialLetter
   if e=json.Unmarshal(raw,&letters);e!=nil{return fail(e)}
   d.Mail[pair]=letters
  }else{
   var u socialUser
   if e=json.Unmarshal(raw,&u);e!=nil{return fail(e)}
   d.Users[id[2:]]=&u
  }
 }
 if e=rows.Err();e!=nil{return fail(e)}
 return tx,nil
}

func inboxWrite(tx *sql.Tx,id string,value any) error {
 raw,e:=json.Marshal(value)
 if e!=nil{return e}
 _,e=tx.Exec("INSERT INTO sonora_inbox(id,value) VALUES($1,$2) ON CONFLICT(id) DO UPDATE SET value=EXCLUDED.value",id,string(raw))
 return e
}
func inboxCommit(tx *sql.Tx,file,pair string,d socialData) error {
 if tx==nil{return socialSave(file,d)}
 for id,u:=range d.Users{
  if e:=inboxWrite(tx,"u/"+id,u);e!=nil{return e}
 }
 if len(d.Mail[pair])==0 {
  if _,e:=tx.Exec("DELETE FROM sonora_inbox WHERE id=$1","m/"+pair);e!=nil{return e}
 }else if e:=inboxWrite(tx,"m/"+pair,d.Mail[pair]);e!=nil{return e}
 return tx.Commit()
}
func inboxPrune(d *socialData,pair string) bool {
 old:=d.Mail[pair]
 now:=time.Now().UnixMilli()
 kept:=old[:0]
 for _,l:=range old{if l.Expires==0 || l.Expires>now{kept=append(kept,l)}}
 if n:=inboxRetention();len(kept)>n{kept=kept[len(kept)-n:]}
 if len(kept)==len(old){return false}
 d.Mail[pair]=kept
 return true
}

func inboxImport(db *sql.DB,path string) error {
 tx,e:=db.Begin()
 if e!=nil{return e}
 defer tx.Rollback()
 if _,e=tx.Exec("LOCK TABLE sonora_inbox IN EXCLUSIVE MODE");e!=nil{return e}
 var used bool
 if e=tx.QueryRow("SELECT EXISTS(SELECT 1 FROM sonora_inbox)").Scan(&used);e!=nil||used{return e}
 raw,e:=os.ReadFile(path)
 if e!=nil{return e}
 var d socialData
 if e=json.Unmarshal(raw,&d);e!=nil{return e}
 if d.Users==nil || d.Mail==nil{return os.ErrInvalid}
 for name,u:=range d.Users{
  if u==nil||u.Links==nil||!socialName.MatchString(name){return os.ErrInvalid}
  if e=inboxWrite(tx,"u/"+name,u);e!=nil{return e}
 }
 for pair:=range d.Mail{
  inboxPrune(&d,pair)
  if e=inboxWrite(tx,"m/"+pair,d.Mail[pair]);e!=nil{return e}
 }
 return tx.Commit()
}

func inboxSQLSummaries(name string,u *socialUser,ids []string,details bool,now int64)(map[string]int,map[string]inboxSummary,error){
 unread:=map[string]int{}
 summaries:=map[string]inboxSummary{}
 if len(ids)==0{return unread,summaries,nil}
 ctx,cancel:=context.WithTimeout(context.Background(),5*time.Second);defer cancel()
 // Exact primary-key lookups avoid scanning unrelated conversations.
 rows,e:=inboxDB.QueryContext(ctx,`
 SELECT f.peer,
 COALESCE(r.n,0),
 CASE WHEN $4 THEN COALESCE(p.value->>'Display','') ELSE '' END,
 CASE WHEN $4 THEN COALESCE(p.value->>'Avatar','') ELSE '' END,
 CASE WHEN $4 THEN COALESCE(p.value->>'Key','') ELSE '' END,
 COALESCE((last.letter->>'At')::bigint,0),
 COALESCE((last.letter->>'Expires')::bigint,0),
 COALESCE(last.letter->>'From',''),
 CASE WHEN COALESCE((last.letter->>'Expires')::bigint,0)=0 AND length(last.letter->>'Body')<=12000 THEN COALESCE(last.letter->>'Body','') ELSE '' END
 FROM unnest($1::text[]) AS f(peer)
 LEFT JOIN sonora_inbox p ON p.id='u/'||f.peer
 LEFT JOIN sonora_inbox m ON m.id='m/'||least(f.peer COLLATE "C",$2::text COLLATE "C")||':'||greatest(f.peer COLLATE "C",$2::text COLLATE "C")
 LEFT JOIN LATERAL (
 SELECT count(*) n FROM jsonb_array_elements(COALESCE(NULLIF(m.value,'null'::jsonb),'[]'::jsonb)) l
 WHERE l->>'From'=f.peer AND COALESCE((l->>'At')::bigint,0)>COALESCE(($3::jsonb->>f.peer)::bigint,0)
 AND (COALESCE((l->>'Expires')::bigint,0)=0 OR (l->>'Expires')::bigint>$5)
 ) r ON true
 LEFT JOIN LATERAL (
 SELECT letter FROM jsonb_array_elements(COALESCE(NULLIF(m.value,'null'::jsonb),'[]'::jsonb)) WITH ORDINALITY a(letter,pos)
 WHERE $4 AND (COALESCE((letter->>'Expires')::bigint,0)=0 OR (letter->>'Expires')::bigint>$5)
 ORDER BY pos DESC LIMIT 1
 ) last ON true
 `,pq.Array(ids),name,inboxJSON(u.Read),details,now)
 if e!=nil{return nil,nil,e}
 defer rows.Close()
 for rows.Next(){
  var id string;var n int;var s inboxSummary
  if e=rows.Scan(&id,&n,&s.Display,&s.Avatar,&s.Key,&s.At,&s.Expires,&s.From,&s.Body);e!=nil{return nil,nil,e}
  if n>0{unread[id]=n};if details{summaries[id]=s}
 }
 return unread,summaries,rows.Err()
}
