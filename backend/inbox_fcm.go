package main

import (
 "crypto"
 "crypto/rand"
 "crypto/rsa"
 "crypto/x509"
 "crypto/sha256"
 "encoding/base64"
 "encoding/json"
 "encoding/pem"
 "net/http"
 "net/url"
 "os"
 "strings"
 "sync"
 "time"
)

var inboxOAuth struct{sync.Mutex; token,project string; expires int64}
func inboxAccess()(string,string){
 inboxOAuth.Lock()
 defer inboxOAuth.Unlock()
 now:=time.Now().Unix()
 if now<inboxOAuth.expires{return inboxOAuth.project,inboxOAuth.token}
 raw,e:=os.ReadFile(os.Getenv("SONORA_FCM_CREDENTIALS"))
 var config map[string]string
 if e!=nil || json.Unmarshal(raw,&config)!=nil{return "",""}
 block,_:=pem.Decode([]byte(config["private_key"]))
 if block==nil{return "",""}
 k,e:=x509.ParsePKCS8PrivateKey(block.Bytes)
 key,ok:=k.(*rsa.PrivateKey)
 if e!=nil||!ok{return "",""}
 const endpoint="https://oauth2.googleapis.com/token"
 enc:=base64.RawURLEncoding.EncodeToString
 claim:=map[string]any{"iss":config["client_email"],"aud":endpoint,"iat":now,"exp":now+3600,"scope":"https://www.googleapis.com/auth/firebase.messaging"}
 data:=enc([]byte(`{"alg":"RS256","typ":"JWT"}`))+"."+enc([]byte(inboxJSON(claim)))
 hash:=sha256.Sum256([]byte(data))
 sig,e:=rsa.SignPKCS1v15(rand.Reader,key,crypto.SHA256,hash[:])
 if e!=nil{return "",""}
 resp,e:=socialPush.PostForm(endpoint,url.Values{"grant_type":{"urn:ietf:params:oauth:grant-type:jwt-bearer"},"assertion":{data+"."+enc(sig)}})
 if e!=nil{return "",""}
 defer resp.Body.Close()
 var out struct{Access string `json:"access_token"`}
 if resp.StatusCode!=200||json.NewDecoder(resp.Body).Decode(&out)!=nil||out.Access==""{return "",""}
 inboxOAuth.project=config["project_id"];inboxOAuth.token=out.Access;inboxOAuth.expires=now+3300
 return inboxOAuth.project,out.Access
}

func inboxFCM(token string){
 project,access:=inboxAccess()
 if access==""{return}
 data:=inboxJSON(map[string]any{"message":map[string]any{"token":token,"data":map[string]string{"whispers":"1"},"android":map[string]string{"priority":"HIGH"}}})
 req,e:=http.NewRequest("POST","https://fcm.googleapis.com/v1/projects/"+url.PathEscape(project)+"/messages:send",strings.NewReader(data))
 if e!=nil{return}
 req.Header.Set("Content-Type","application/json")
 req.Header.Set("Authorization","Bearer "+access)
 if resp,e:=socialPush.Do(req);e==nil{resp.Body.Close()}
}
