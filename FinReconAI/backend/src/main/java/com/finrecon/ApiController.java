package com.finrecon;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import static com.finrecon.Models.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final ReconciliationService service;
    private final AiClient ai;
    public ApiController(ReconciliationService service,AiClient ai) {this.service=service;this.ai=ai;}
    @GetMapping("/health") public Map<String,Object> health(){return ai.health();}
    @GetMapping("/invoices") public List<InvoiceRecord> list(){return service.list();}
    @GetMapping("/invoices/{id}") public Detail get(@PathVariable String id){return service.detail(id);}
    @GetMapping("/purchase-orders") public List<Map<String,Object>> pos(){return service.purchaseOrders();}
    @GetMapping("/payments") public List<Map<String,Object>> payments(){return service.allPayments();}
    @PostMapping("/purchase-orders") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> addPo(@Valid @RequestBody PurchaseOrderEntry entry){return service.addPurchaseOrder(entry);}
    @PostMapping("/payments") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> addPayment(@Valid @RequestBody PaymentEntry entry){return service.addPayment(entry);}
    @PostMapping(value="/invoices/upload",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceRecord upload(@RequestParam("file") MultipartFile file) throws IOException {
        byte[] bytes=file.getBytes();
        if(bytes.length<5 || bytes.length>8*1024*1024 || !new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Upload a PDF under 8 MiB.");
        String name=file.getOriginalFilename()==null?"invoice.pdf":file.getOriginalFilename().replaceAll("[/\\\\\\p{Cntrl}]","_");
        if(name.length()>255) name=name.substring(0,255);
        var extracted=ai.extract(bytes,name);
        return service.create(extracted.invoice(),name,extracted.extractionMode());
    }
    @PostMapping("/invoices") @ResponseStatus(HttpStatus.CREATED)
    public InvoiceRecord manual(@Valid @RequestBody Invoice i){return service.create(i,"Manual entry","manual");}
    @PutMapping("/invoices/{id}") public InvoiceRecord edit(@PathVariable String id,@Valid @RequestBody Invoice i){return service.edit(id,i);}
    @PostMapping("/invoices/{id}/recheck") public InvoiceRecord recheck(@PathVariable String id){return service.recheck(id);}
    @PostMapping("/invoices/{id}/approve") public ResponseEntity<InvoiceRecord> approve(@PathVariable String id,@Valid @RequestBody Decision d){
        var updated=service.approve(id,d.note());
        return ResponseEntity.status(updated.status().equals("APPROVED")?HttpStatus.OK:HttpStatus.CONFLICT).body(updated);
    }
    @PostMapping("/invoices/{id}/reject") public InvoiceRecord reject(@PathVariable String id,@Valid @RequestBody Decision d){return service.reject(id,d.note());}
}
