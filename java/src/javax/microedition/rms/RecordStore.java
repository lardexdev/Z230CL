package javax.microedition.rms;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * File-backed MIDP RMS. Stores live under a root set by the runtime:
 * files/z230/efs/java/<suiteId>/rms/<store>.rms (Android internal storage).
 * Format: magic, nextId, then (id,len,bytes) entries; rewritten atomically
 * (tmp + rename) on every mutation so a crash cannot corrupt the store.
 */
public class RecordStore {
    public static final int AUTHMODE_PRIVATE=0, AUTHMODE_ANY=1;
    private static volatile File rootDir;
    private static final Map<String,RecordStore> open=new HashMap<>();

    private final String name; private final File file;
    private final TreeMap<Integer,byte[]> records=new TreeMap<>();
    private int nextId=1, version; private long lastModified;
    private final List<RecordListener> listeners=new ArrayList<>();
    private boolean closed;

    public static void setRootDir(File dir){ rootDir=dir; }
    public static File rootDir(){ return rootDir; }

    private RecordStore(String name,File file){this.name=name;this.file=file;}

    public static synchronized RecordStore openRecordStore(String name,boolean create)
            throws RecordStoreException {
        if(rootDir==null) throw new RecordStoreException("RMS root not set by runtime");
        RecordStore rs=open.get(name);
        if(rs!=null&&!rs.closed) return rs;
        File f=new File(rootDir,sanitize(name)+".rms");
        if(!f.exists()&&!create) throw new RecordStoreNotFoundException(name);
        rs=new RecordStore(name,f);
        rs.load();
        open.put(name,rs);
        return rs;
    }
    public static RecordStore openRecordStore(String name,boolean create,int auth,boolean writable)
            throws RecordStoreException { return openRecordStore(name,create); }
    public static String[] listRecordStores(){
        if(rootDir==null||!rootDir.isDirectory())return null;
        String[] names=rootDir.list((d,n)->n.endsWith(".rms"));
        if(names==null||names.length==0)return null;
        for(int i=0;i<names.length;i++)names[i]=names[i].substring(0,names[i].length()-4);
        return names;
    }
    public static synchronized void deleteRecordStore(String name) throws RecordStoreException {
        RecordStore rs=open.remove(name);
        if(rs!=null)rs.closed=true;
        File f=new File(rootDir,sanitize(name)+".rms");
        if(!f.delete()&&f.exists())throw new RecordStoreException("delete failed: "+name);
    }
    private static String sanitize(String n){return n.replaceAll("[^A-Za-z0-9._-]","_");}

    private void load() throws RecordStoreException {
        if(!file.exists()){ save(); return; }
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(in.readInt()!=0x5A323330)throw new RecordStoreException("bad RMS magic: "+name);
            nextId=in.readInt(); version=in.readInt(); lastModified=in.readLong();
            int count=in.readInt();
            for(int i=0;i<count;i++){
                int id=in.readInt(), len=in.readInt();
                byte[] b=in.readNBytes(len);
                if(b.length!=len)throw new RecordStoreException("truncated RMS: "+name);
                records.put(id,b);
            }
        }catch(IOException e){throw new RecordStoreException(e.toString());}
    }
    private synchronized void save() throws RecordStoreException {
        try{
            file.getParentFile().mkdirs();
            File tmp=new File(file.getParentFile(),file.getName()+".tmp");
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp))){
                out.writeInt(0x5A323330); out.writeInt(nextId); out.writeInt(version);
                out.writeLong(lastModified); out.writeInt(records.size());
                for(Map.Entry<Integer,byte[]> e:records.entrySet()){
                    out.writeInt(e.getKey()); out.writeInt(e.getValue().length);
                    out.write(e.getValue());
                }
            }
            Files.move(tmp.toPath(),file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }catch(IOException e){throw new RecordStoreException(e.toString());}
    }
    private void checkOpen() throws RecordStoreNotOpenException {
        if(closed)throw new RecordStoreNotOpenException(name);
    }
    public synchronized void closeRecordStore() throws RecordStoreException {
        checkOpen(); closed=true; open.remove(name,this);
    }
    public String getName(){return name;}
    public synchronized int getVersion(){return version;}
    public synchronized int getNumRecords(){return records.size();}
    public synchronized int getSize(){
        int s=0; for(byte[] b:records.values())s+=b.length+8; return s;
    }
    public synchronized int getSizeAvailable(){return 1024*1024-getSize();}
    public synchronized long getLastModified(){return lastModified;}
    public synchronized int getNextRecordID(){return nextId;}

    public synchronized int addRecord(byte[] data,int off,int len) throws RecordStoreException {
        checkOpen();
        int id=nextId++;
        records.put(id,Arrays.copyOfRange(data,off,off+len));
        version++; lastModified=System.currentTimeMillis(); save();
        for(RecordListener l:listeners)l.recordAdded(this,id);
        return id;
    }
    public synchronized void setRecord(int id,byte[] data,int off,int len) throws RecordStoreException {
        checkOpen();
        if(!records.containsKey(id))throw new InvalidRecordIDException(""+id);
        records.put(id,Arrays.copyOfRange(data,off,off+len));
        version++; lastModified=System.currentTimeMillis(); save();
        for(RecordListener l:listeners)l.recordChanged(this,id);
    }
    public synchronized void deleteRecord(int id) throws RecordStoreException {
        checkOpen();
        if(records.remove(id)==null)throw new InvalidRecordIDException(""+id);
        version++; lastModified=System.currentTimeMillis(); save();
        for(RecordListener l:listeners)l.recordDeleted(this,id);
    }
    public synchronized byte[] getRecord(int id) throws RecordStoreException {
        checkOpen();
        byte[] b=records.get(id);
        if(b==null)throw new InvalidRecordIDException(""+id);
        return b.clone();
    }
    public synchronized int getRecord(int id,byte[] buffer,int off) throws RecordStoreException {
        byte[] b=getRecord(id);
        System.arraycopy(b,0,buffer,off,b.length);
        return b.length;
    }
    public synchronized int getRecordSize(int id) throws RecordStoreException {
        checkOpen();
        byte[] b=records.get(id);
        if(b==null)throw new InvalidRecordIDException(""+id);
        return b.length;
    }
    public void addRecordListener(RecordListener l){listeners.add(l);}
    public void removeRecordListener(RecordListener l){listeners.remove(l);}
    public void setMode(int auth,boolean writable){}

    public RecordEnumeration enumerateRecords(RecordFilter filter,RecordComparator comp,boolean keepUpdated){
        return new EnumImpl(filter,comp);
    }
    private class EnumImpl implements RecordEnumeration {
        private final RecordFilter filter; private final RecordComparator comp;
        private List<Integer> ids; private int pos;
        EnumImpl(RecordFilter f,RecordComparator c){filter=f;comp=c;rebuild();}
        public void rebuild(){
            synchronized(RecordStore.this){
                ids=new ArrayList<>();
                for(Map.Entry<Integer,byte[]> e:records.entrySet())
                    if(filter==null||filter.matches(e.getValue()))ids.add(e.getKey());
                if(comp!=null)ids.sort((a,b)->comp.compare(records.get(a),records.get(b)));
            }
            pos=0;
        }
        public int numRecords(){return ids.size();}
        public boolean hasNextElement(){return pos<ids.size();}
        public boolean hasPreviousElement(){return pos>0;}
        public int nextRecordId() throws RecordStoreException {
            if(!hasNextElement())throw new InvalidRecordIDException("end");
            return ids.get(pos++);
        }
        public byte[] nextRecord() throws RecordStoreException {return getRecord(nextRecordId());}
        public int previousRecordId() throws RecordStoreException {
            if(!hasPreviousElement())throw new InvalidRecordIDException("start");
            return ids.get(--pos);
        }
        public byte[] previousRecord() throws RecordStoreException {return getRecord(previousRecordId());}
        public void reset(){pos=0;}
        public void keepUpdated(boolean k){}
        public boolean isKeptUpdated(){return false;}
        public void destroy(){ids=List.of();}
    }
}
