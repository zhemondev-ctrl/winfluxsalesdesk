// Manager-authorized, roster-bound staging. Never activates CRM access.
Deno.serve(async (req: Request) => {
  const respond = (status: number, body: Record<string, unknown>) =>
    new Response(JSON.stringify(body), {status, headers: {"Content-Type":"application/json", "Cache-Control":"no-store"}});
  if (req.method !== "POST") return respond(405,{error:"method_not_allowed"});
  const auth = req.headers.get("authorization") ?? "";
  if (!/^Bearer [A-Za-z0-9._-]{20,8192}$/.test(auth)) return respond(401,{error:"authentication_required"});
  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return respond(503,{error:"configuration_required"});
  const base = url.replace(/\/$/,"");
  const serviceHeaders = {"apikey":service,"Authorization":"Bearer "+service,"Content-Type":"application/json"};
  const call = (path:string, options:RequestInit) => fetch(base+path,{...options,redirect:"error",signal:AbortSignal.timeout(10000)});
  try {
    const callerResponse = await call("/auth/v1/user",{headers:{"apikey":anon,"Authorization":auth}});
    if (!callerResponse.ok) return respond(401,{error:"authentication_required"});
    const caller = await callerResponse.json();
    if (typeof caller.id !== "string" || !/^[0-9a-f-]{36}$/i.test(caller.id)) return respond(401,{error:"authentication_required"});
    const reader=req.body?.getReader();
    if(!reader) return respond(400,{error:"invalid_request"});
    const chunks:Uint8Array[]=[]; let length=0;
    while(true){const {done,value}=await reader.read();if(done)break;length+=value.byteLength;if(length>1024){await reader.cancel();return respond(413,{error:"request_too_large"});}chunks.push(value);}
    const raw=new Uint8Array(length);let offset=0;for(const chunk of chunks){raw.set(chunk,offset);offset+=chunk.length;}
    let body;try{body=JSON.parse(new TextDecoder().decode(raw));}catch{return respond(400,{error:"invalid_request"});}
    if(!body||typeof body!=="object"||Array.isArray(body)||Object.keys(body).length!==1||typeof body.job_id!=="string"||!/^WIN[0-9]{4}$/.test(body.job_id))return respond(400,{error:"invalid_job_id"});
    const job=body.job_id;
    const lookup=()=>call("/rest/v1/rpc/wf_employee_provision_lookup",{method:"POST",headers:serviceHeaders,body:JSON.stringify({p_manager:caller.id,p_job:job})});
    const allowed=await lookup();
    if(!allowed.ok)return respond(503,{error:"roster_unavailable"});
    const rows=await allowed.json();
    if(!Array.isArray(rows)||rows.length!==1)return respond(403,{error:"not_authorized_or_not_in_roster"});
    const roster=rows[0];
    if(roster.employee_id!==job||typeof roster.org_id!=="string"||typeof roster.display_name!=="string")return respond(503,{error:"invalid_roster"});
    // Cryptographically random, unique initial secret; returned only to the authenticated manager.
    const password="A!"+crypto.randomUUID()+"z9";
    const email=job.toLowerCase()+"@staff-login.trendflux.space";
    const created=await call("/auth/v1/admin/users",{method:"POST",headers:serviceHeaders,body:JSON.stringify({email,password,email_confirm:true,app_metadata:{wf_onboarding:"pending"}})});
    if(!created.ok)return respond(created.status===422||created.status===409?409:502,{error:"auth_creation_not_confirmed"});
    const user=await created.json();
    if(typeof user.id!=="string"||!/^[0-9a-f-]{36}$/i.test(user.id))return respond(502,{error:"manual_reconciliation_required"});
    const stillAllowed=await lookup();
    if(!stillAllowed.ok)return respond(409,{error:"manual_reconciliation_required"});
    const current=await stillAllowed.json();
    if(!Array.isArray(current)||current.length!==1||current[0].org_id!==roster.org_id)return respond(409,{error:"manual_reconciliation_required"});
    const member=await call("/rest/v1/wf_members",{method:"POST",headers:{...serviceHeaders,"Prefer":"return=minimal"},body:JSON.stringify({org_id:roster.org_id,user_id:user.id,role:"agent",active:false,display_name:roster.display_name})});
    if(!member.ok)return respond(409,{error:"manual_reconciliation_required"});
    return respond(201,{job_id:job,auth_created:true,membership_active:false,temporary_password:password,first_login_required:true});
  }catch{return respond(502,{error:"request_not_confirmed_check_account_before_retry"});}
});
