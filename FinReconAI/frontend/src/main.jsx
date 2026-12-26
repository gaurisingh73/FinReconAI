import React,{useEffect,useMemo,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {LayoutDashboard,FileText,ClipboardList,Wallet,Upload,Plus,Search,Filter,ArrowUpRight,CheckCircle2,AlertTriangle,Clock,ChevronRight,RefreshCw,X,FileDown,ShieldCheck,Workflow,Menu,Check,Edit3,Activity} from 'lucide-react';
import './style.css';

const money=v=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:2}).format(Number(v||0));
const pretty=s=>({PENDING_REVIEW:'Pending review',NEEDS_ATTENTION:'Needs attention',APPROVED:'Reconciled',REJECTED:'Rejected'}[s]||s);
const statusClass=s=>({PENDING_REVIEW:'pending',NEEDS_ATTENTION:'attention',APPROVED:'approved',REJECTED:'rejected'}[s]||'neutral');
const displayDate=s=>s?new Date(s).toLocaleDateString('en-IN',{day:'2-digit',month:'short',year:'numeric'}):'—';
const empty={vendorCode:'',invoiceNumber:'',poNumber:'',invoiceDate:new Date().toISOString().slice(0,10),subtotal:'',gstRate:'18',gstAmount:'',total:''};
async function api(path,opts={}){
  const response=await fetch('/api'+path,{...opts,headers:opts.body instanceof FormData?opts.headers:{'Content-Type':'application/json',...opts.headers}});
  const raw=await response.text(); let data;try{data=JSON.parse(raw)}catch{data={message:raw||'Request failed'}}
  if(!response.ok){const e=new Error(data.message|| (data.status==='NEEDS_ATTENTION'?'Approval blocked: new discrepancies were detected.':'Request failed ('+response.status+')'));e.data=data;throw e;}
  return data;
}
function Badge({status}){return <span className={'badge '+statusClass(status)}><span className="dot"/>{pretty(status)}</span>}
function App(){
 const [tab,setTab]=useState('overview'),[invoices,setInvoices]=useState([]),[pos,setPos]=useState([]),[payments,setPayments]=useState([]),[health,setHealth]=useState(null),[loading,setLoading]=useState(true),[error,setError]=useState(''),[toast,setToast]=useState(''),[query,setQuery]=useState(''),[filter,setFilter]=useState('ALL'),[detail,setDetail]=useState(null),[modal,setModal]=useState(null),[busy,setBusy]=useState(false),[note,setNote]=useState(''),[mobile,setMobile]=useState(false);
 const refresh=async()=>{setLoading(true);try{const [a,b,c,d]=await Promise.all([api('/invoices'),api('/purchase-orders'),api('/payments'),api('/health')]);setInvoices(a);setPos(b);setPayments(c);setHealth(d);setError('')}catch(e){setError(e.message)}finally{setLoading(false)}};
 useEffect(()=>{refresh()},[]);
 useEffect(()=>{if(!toast)return;let t=setTimeout(()=>setToast(''),5000);return()=>clearTimeout(t)},[toast]);
 const open=async(id)=>{setNote('');setError('');try{setDetail(await api('/invoices/'+id))}catch(e){setError(e.message)}};
 const navigate=t=>{setTab(t);setFilter('ALL');setQuery('');setDetail(null);setMobile(false)};
 const count=s=>invoices.filter(i=>i.status===s).length;
 const filtered=useMemo(()=>invoices.filter(r=>(filter==='ALL'||r.status===filter)&&[r.invoice.invoiceNumber,r.invoice.vendorCode,r.invoice.poNumber,r.sourceName].some(v=>v.toLowerCase().includes(query.toLowerCase()))),[invoices,filter,query]);
 const approvedAmount=invoices.filter(x=>x.status==='APPROVED').reduce((a,b)=>a+Number(b.invoice.total),0);
 async function addReference(path,body){
   setBusy(true);setError('');
   try{await api(path,{method:'POST',body:JSON.stringify(body)});setModal(null);setToast('Reference record added. Recheck affected invoices.');await refresh();}
   catch(e){setError(e.message)}finally{setBusy(false)}
 }
 async function mutate(path,body,method='POST'){
  setBusy(true);setError('');
  try{
   const updated=await api(path,{method,body:body instanceof FormData?body:body?JSON.stringify(body):undefined});
   setModal(null);setNote('');setToast(updated.status==='APPROVED'?'Invoice reconciled':updated.status==='REJECTED'?'Invoice rejected':'Reconciliation checks completed');
   await refresh();await open(updated.id);
  }catch(e){setError(e.message);if(e.data?.id){await refresh();await open(e.data.id);setError(e.message)}}
  finally{setBusy(false)}
 }
 function exportReport(r){
  const h=['invoice_number','supplier','po_number','status','check','result','detail'];
  const esc=s=>'"'+String(s??'').replaceAll('"','""')+'"';
  // Prevent spreadsheet formula injection from document-controlled fields.
  const safe=s=>/^[=+\-@\t\r]/.test(String(s))?"'"+s:s;
  const rows=[h,...r.report.checks.map(c=>[r.invoice.invoiceNumber,r.invoice.vendorCode,r.invoice.poNumber,r.status,c.label,c.passed?'PASS':'FAIL',c.detail])];
  const blob=new Blob([rows.map(row=>row.map(v=>esc(safe(v))).join(',')).join('\n')],{type:'text/csv;charset=utf-8'});
  const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download='reconciliation-'+r.id+'.csv';a.click();URL.revokeObjectURL(url);
 }
 const nav=[['overview',LayoutDashboard,'Overview'],['invoices',FileText,'Invoices'],['purchase',ClipboardList,'Purchase orders'],['payments',Wallet,'Payments']];
 const r=detail?.record;
 return <div className="app">
 <aside className={'sidebar '+(mobile?'open':'')}>
   <div className="brand"><div className="mark"><Workflow size={23}/></div><div>FinRecon <b>AI</b><span>FINANCE WORKSPACE</span></div></div>
   <div className="nav-label">WORKSPACE</div>
   <nav>{nav.map(([key,Icon,label])=><button key={key} className={tab===key?'active':''} onClick={()=>navigate(key)}><Icon size={19}/>{label}{key==='invoices'&&count('NEEDS_ATTENTION')>0&&<span className="nav-count">{count('NEEDS_ATTENTION')}</span>}</button>)}</nav>
   <div className="side-bottom"><div className="system"><span className={'signal '+(health?.status==='ok'?'online':'')}/><div><strong>{health?.status==='ok'?'AI service connected':'AI service offline'}</strong><small>{health?.extractionMode==='gemini'?'Gemini extraction':'Local demo extraction'}</small></div></div><div className="separator"/><div className="profile"><div className="avatar">FR</div><div><b>Finance reviewer</b><small>Local workspace</small></div><ShieldCheck size={17}/></div></div>
 </aside>
 <main>
   <header className="topbar"><div className="crumb"><button className="icon mobile-toggle" onClick={()=>setMobile(!mobile)} aria-label="Open menu"><Menu/></button>Workspace <ChevronRight size={15}/> <b>{nav.find(n=>n[0]===tab)?.[2]}</b></div><button className="icon" onClick={refresh} aria-label="Refresh" title="Refresh"><RefreshCw size={18} className={loading?'spin':''}/></button></header>
   <div className="content">
    {error&&<div className="feedback error" role="alert"><AlertTriangle size={18}/>{error}<button className="icon" aria-label="Dismiss error" onClick={()=>setError('')}><X size={16}/></button></div>}
    {toast&&<div className="feedback success" role="status"><CheckCircle2 size={18}/>{toast}</div>}
    <div className="heading"><div><div className="eyebrow">ACCOUNTS PAYABLE</div><h1>{tab==='overview'?'Reconciliation overview':nav.find(n=>n[0]===tab)?.[2]}</h1><p>{tab==='overview'?'Review invoice matches, investigate exceptions, and approve verified records.':tab==='invoices'?'Manage invoice records and review reconciliation results.':tab==='purchase'?'Reference purchase orders used to validate invoice amounts and suppliers.':'Payment records used to verify settled amounts.'}</p></div>{['overview','invoices'].includes(tab)&&<div className="actions"><button className="secondary" onClick={()=>setModal({type:'manual',invoice:empty})}><Plus size={17}/> Manual entry</button><button className="primary" onClick={()=>setModal({type:'upload'})}><Upload size={17}/> Upload invoice</button></div>}{tab==='purchase'&&<button className="primary" onClick={()=>setModal({type:"po"})}><Plus size={17}/> Add purchase order</button>}{tab==='payments'&&<button className="primary" onClick={()=>setModal({type:"payment"})}><Plus size={17}/> Add payment record</button>}</div>
    {tab==='overview'&&<>
      <div className="metrics">
       {[[FileText,'Total invoices',invoices.length,'All submitted documents','blue'],[Clock,'Pending approval',count('PENDING_REVIEW'),'All checks passed','amber'],[AlertTriangle,'Exceptions',count('NEEDS_ATTENTION'),'Require investigation','red'],[CheckCircle2,'Reconciled value',money(approvedAmount),count('APPROVED')+' approved invoices','green']].map(([Icon,label,value,sub,color])=><article className="metric" key={label}><div className="metric-top"><span>{label}</span><div className={'metric-icon '+color}><Icon size={18}/></div></div><strong>{value}</strong><small>{sub}</small></article>)}
      </div>
      <div className="summary-grid">
       <section className="panel distribution"><div className="panel-head"><div><h2>Reconciliation status</h2><p>Current invoice queue</p></div><Activity size={19}/></div><div className="chart-wrap">
       <div className="donut" style={{background:invoices.length?`conic-gradient(#0d8a75 0 ${count('APPROVED')/invoices.length*100}%,#e8ac4b 0 ${(count('APPROVED')+count('PENDING_REVIEW'))/invoices.length*100}%,#e46b65 0 ${(count('APPROVED')+count('PENDING_REVIEW')+count('NEEDS_ATTENTION'))/invoices.length*100}%,#a8b2bb 0 100%)`:'#e9eeed'}}><div><strong>{invoices.length}</strong><small>Invoices</small></div></div>
       <div className="legend">{[['APPROVED','green'],['PENDING_REVIEW','amber'],['NEEDS_ATTENTION','red'],['REJECTED','gray']].map(([s,c])=><div key={s}><span className={'legend-dot '+c}/><span>{pretty(s)}</span><b>{count(s)}</b></div>)}</div></div></section>
       <section className="panel pipeline"><div className="panel-head"><div><h2>Reconciliation workflow</h2><p>LangGraph · human-controlled</p></div><Workflow size={20}/></div><div className="steps">{[[Upload,'Extract invoice data','PDF → structured fields'],[ClipboardList,'Validate financial records','GST · PO · duplicates · payments'],[CheckCircle2,'Human review','Approve or reject with audit history']].map(([Icon,t,s],i)=><div className="step" key={t}><div className="step-icon"><Icon size={19}/></div><div><b>{t}</b><small>{s}</small></div>{i===2?<ShieldCheck size={17} className="muted"/>:null}</div>)}</div></section>
      </div>
    </>}
    {['overview','invoices'].includes(tab)&&<section className="panel table-panel"><div className="panel-head"><div><h2>{tab==='overview'?'Invoice queue':'All invoices'}</h2><p>{invoices.length} records · {count('NEEDS_ATTENTION')} exceptions</p></div>{tab==='overview'&&<button className="text-button" onClick={()=>navigate('invoices')}>View all <ArrowUpRight size={16}/></button>}</div>
      <div className="toolbar"><div className="search"><Search size={18}/><input aria-label="Search invoices" value={query} onChange={e=>setQuery(e.target.value)} placeholder="Search invoice, supplier or PO…"/></div><div className="select"><Filter size={16}/><select aria-label="Filter status" value={filter} onChange={e=>setFilter(e.target.value)}>{['ALL','PENDING_REVIEW','NEEDS_ATTENTION','APPROVED','REJECTED'].map(s=><option key={s} value={s}>{s==='ALL'?'All statuses':pretty(s)}</option>)}</select></div></div>
      <div className="table-scroll"><table><thead><tr><th>Invoice / supplier</th><th>Purchase order</th><th>Invoice date</th><th>Amount</th><th>Status</th><th>Exceptions</th><th/></tr></thead><tbody>{filtered.map(x=><tr key={x.id}><td><button className="row-link" onClick={()=>open(x.id)}><div className="doc-icon"><FileText size={18}/></div><div><b>{x.invoice.invoiceNumber}</b><small>{x.invoice.vendorCode}</small></div></button></td><td>{x.invoice.poNumber}</td><td>{displayDate(x.invoice.invoiceDate)}</td><td className="amount">{money(x.invoice.total)}</td><td><Badge status={x.status}/></td><td><span className={x.report.failedCount?'exception':''}>{x.report.failedCount||'—'}</span></td><td><button className="icon" onClick={()=>open(x.id)} aria-label={'Review '+x.invoice.invoiceNumber}><ChevronRight size={18}/></button></td></tr>)}</tbody></table>
      {!filtered.length&&<div className="empty"><div className="empty-icon"><FileText size={28}/></div><h3>{loading?'Loading invoices…':invoices.length?'No matching invoices':'No invoices yet'}</h3><p>{invoices.length?'Try a different search or status.':'Upload one of the included sample PDFs or enter invoice data manually.'}</p>{!invoices.length&&!loading&&<button className="primary" onClick={()=>setModal({type:'upload'})}><Upload size={16}/> Upload invoice</button>}</div>}</div>
      <footer className="table-footer">Showing {filtered.length} of {invoices.length} invoices</footer>
    </section>}
    {tab==='purchase'&&<section className="panel table-panel"><div className="panel-head"><h2>Purchase order register</h2><span className="badge neutral">Local reference data</span></div><div className="table-scroll"><table><thead><tr><th>PO number</th><th>Supplier</th><th>Subtotal</th><th>GST rate</th></tr></thead><tbody>{pos.map(p=><tr key={p.poNumber}><td><b>{p.poNumber}</b></td><td>{p.vendorName}<small className="second">{p.vendorCode}</small></td><td>{money(p.subtotal)}</td><td>{p.gstRate}%</td></tr>)}</tbody></table></div></section>}
    {tab==='payments'&&<section className="panel table-panel"><div className="panel-head"><h2>Payment register</h2><span className="badge neutral">Local reference data</span></div><div className="table-scroll"><table><thead><tr><th>Payment ID</th><th>Invoice</th><th>Supplier</th><th>Amount</th><th>Status</th></tr></thead><tbody>{payments.map(p=><tr key={p.paymentId}><td><b>{p.paymentId}</b></td><td>{p.invoiceNumber}</td><td>{p.vendorCode}</td><td>{money(p.amount)}</td><td><span className={'badge '+(p.status==='SETTLED'?'approved':'pending')}>{p.status}</span></td></tr>)}</tbody></table></div></section>}
    <div className="disclaimer"><ShieldCheck size={15}/> Local prototype · No actual payments are initiated. Review extracted fields against the original invoice.</div>
   </div>
 </main>
 {r&&<div className="drawer-overlay" onClick={()=>setDetail(null)}><aside className="drawer" onClick={e=>e.stopPropagation()}><div className="drawer-header"><div><span className="eyebrow">INVOICE REVIEW</span><h2>{r.invoice.invoiceNumber}</h2><small>{r.sourceName} · {r.extractionMode} extraction</small></div><button className="icon" aria-label="Close invoice" onClick={()=>setDetail(null)}><X/></button></div>
 <div className="drawer-content">{error&&<div className="feedback error">{error}</div>}<div className="invoice-total"><span>Invoice amount</span><strong>{money(r.invoice.total)}</strong><Badge status={r.status}/></div>
 <section className="detail-section"><div className="section-title"><h3>Extracted invoice fields</h3>{!['APPROVED','REJECTED'].includes(r.status)&&<button className="text-button" onClick={()=>setModal({type:'edit',invoice:r.invoice,id:r.id})}><Edit3 size={15}/> Correct fields</button>}</div><div className="field-grid">{[['Supplier',r.invoice.vendorCode],['Purchase order',r.invoice.poNumber],['Invoice date',displayDate(r.invoice.invoiceDate)],['Subtotal',money(r.invoice.subtotal)],['GST rate',r.invoice.gstRate+'%'],['GST amount',money(r.invoice.gstAmount)]].map(([k,v])=><div key={k}><small>{k}</small><b>{v}</b></div>)}</div></section>
 <section className="detail-section"><div className="section-title"><h3>Discrepancy report</h3><button className="text-button" onClick={()=>exportReport(r)}><FileDown size={16}/> CSV</button></div><p className="sub">{r.report.failedCount} discrepancies · {r.report.checks.length} checks</p>{r.report.checks.map(c=><div className={'check-row '+(!c.passed?'failed':'')} key={c.code}>{c.passed?<CheckCircle2 size={20}/>:<AlertTriangle size={20}/>}<div><b>{c.label}</b><p>{c.detail}</p></div><span>{c.passed?'PASS':'FAIL'}</span></div>)}</section>
 <section className="detail-section"><h3>Agent execution trace</h3><div className="trace">{r.report.trace.map((t,i)=><span key={t}><span>{i+1}</span>{t.replaceAll('_',' ')}</span>)}</div></section>
 <section className="detail-section"><h3>Audit history</h3><div className="audit">{detail.audit.map((a,i)=><div key={i}><span className="audit-dot"/><div><b>{a.action.replaceAll('_',' ')}</b><p>{a.note}</p><small>{new Date(a.occurredAt).toLocaleString('en-IN')}</small></div></div>)}</div></section>
 {!['APPROVED','REJECTED'].includes(r.status)&&<section className="detail-section"><h3>Reviewer decision</h3><label htmlFor="note">Decision note (required)</label><textarea id="note" value={note} onChange={e=>setNote(e.target.value)} maxLength={500} placeholder="Confirm the original invoice and record your reason…"/><p className="sub">{r.report.eligibleForApproval?'All checks passed. Approval will rerun validation.':'Resolve discrepancies or reject this invoice before proceeding.'}</p></section>}
 </div>
 {!['APPROVED','REJECTED'].includes(r.status)&&<div className="drawer-footer"><button disabled={busy} className="secondary" onClick={()=>mutate('/invoices/'+r.id+'/recheck')}><RefreshCw size={16}/> Recheck</button><button disabled={busy||!note.trim()} className="danger" onClick={()=>mutate('/invoices/'+r.id+'/reject',{note})}>Reject</button><button disabled={busy||!note.trim()||!r.report.eligibleForApproval} className="primary" onClick={()=>mutate('/invoices/'+r.id+'/approve',{note})}><Check size={17}/> Approve</button></div>}
 </aside></div>}
 {modal&&<div className="modal-overlay" onClick={()=>!busy&&setModal(null)}><div className="modal" role="dialog" aria-modal="true" aria-label={modal.type==='upload'?'Upload invoice':'Invoice details'} onClick={e=>e.stopPropagation()}><div className="panel-head"><div><h2>{modal.type==='upload'?'Upload invoice':modal.type==='edit'?'Correct invoice fields':modal.type==='po'?'Add purchase order':modal.type==='payment'?'Add payment record':'Enter invoice details'}</h2><p>{modal.type==='upload'?'Extract and reconcile a PDF invoice.':'Review the original document before submitting.'}</p></div><button className="icon" disabled={busy} onClick={()=>setModal(null)} aria-label="Close"><X/></button></div>{error&&<div className="feedback error">{error}</div>}
 {modal.type==='upload'?<form onSubmit={e=>{e.preventDefault();const file=e.currentTarget.file.files[0];if(!file)return;const data=new FormData();data.append('file',file);mutate('/invoices/upload',data)}}><label className="drop"><Upload size={30}/><b>Choose a PDF invoice</b><small>PDF up to 8 MiB</small><input required type="file" name="file" accept=".pdf,application/pdf"/></label><div className="notice">{health?.extractionMode==='gemini'?'Gemini mode sends the selected PDF to Google for extraction. Only upload authorized documents.':'Demo mode: use the bundled sample PDFs. No document is sent to an external AI provider.'}</div><button className="primary full" disabled={busy}>{busy?'Extracting and checking…':'Extract and reconcile'}</button></form>:['po','payment'].includes(modal.type)?<ReferenceForm type={modal.type} busy={busy} onSubmit={values=>addReference(modal.type==='po'?'/purchase-orders':'/payments',values)}/>:<InvoiceForm initial={modal.invoice} busy={busy} onSubmit={i=>mutate(modal.type==='edit'?'/invoices/'+modal.id:'/invoices',i,modal.type==='edit'?'PUT':'POST')}/>}
 </div></div>}
 </div>
}
function InvoiceForm({initial,busy,onSubmit}){const [form,setForm]=useState(initial);const fields=[['vendorCode','Supplier code','text'],['invoiceNumber','Invoice number','text'],['poNumber','Purchase order','text'],['invoiceDate','Invoice date','date'],['subtotal','Subtotal (INR)','number'],['gstRate','GST rate (%)','number'],['gstAmount','GST amount (INR)','number'],['total','Grand total (INR)','number']];return <form onSubmit={e=>{e.preventDefault();onSubmit(form)}}><div className="form-grid">{fields.map(([id,label,type])=><label key={id} htmlFor={id}>{label}<input id={id} required type={type} min={type==='number'?0:undefined} max={id==='gstRate'?100:undefined} step={type==='number'?'0.01':undefined} value={form[id]} onChange={e=>setForm({...form,[id]:e.target.value})}/></label>)}</div><button className="primary full" disabled={busy}>{busy?'Checking…':'Save and run checks'}</button></form>}
function ReferenceForm({type,busy,onSubmit}){
 const fields=type==='po'?[['poNumber','PO number','text'],['vendorCode','Supplier code','text'],['vendorName','Supplier name','text'],['subtotal','Subtotal (INR)','number'],['gstRate','GST rate (%)','number']]:[['paymentId','Payment ID','text'],['vendorCode','Supplier code','text'],['invoiceNumber','Invoice number','text'],['amount','Amount (INR)','number'],['status','Status','select']];
 const [values,setValues]=useState(type==='po'?{poNumber:'',vendorCode:'',vendorName:'',subtotal:'',gstRate:'18'}:{paymentId:'',vendorCode:'',invoiceNumber:'',amount:'',status:'SETTLED'});
 return <form onSubmit={e=>{e.preventDefault();onSubmit(values)}}><div className="form-grid">{fields.map(([key,label,kind])=><label key={key}>{label}{kind==='select'?<select value={values[key]} onChange={e=>setValues({...values,[key]:e.target.value})}>{['SETTLED','PENDING','FAILED'].map(s=><option key={s}>{s}</option>)}</select>:<input required type={kind} min={kind==='number'?0:undefined} max={key==='gstRate'?100:undefined} step={kind==='number'?'0.01':undefined} value={values[key]} onChange={e=>setValues({...values,[key]:e.target.value})}/>}</label>)}</div><p className="notice">This records a reference only. It does not create a real purchase order or initiate a payment. Recheck any affected invoice after saving.</p><button className="primary full" disabled={busy}>{busy?'Saving…':'Save record'}</button></form>
}
createRoot(document.getElementById('root')).render(<App/>);
