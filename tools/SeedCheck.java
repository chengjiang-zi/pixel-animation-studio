import java.sql.*;
import java.nio.file.*;
class SeedCheck {
 static void apply(Connection c,String file)throws Exception{for(String sql:Files.readString(Path.of(file)).replaceAll("(?m)^--.*$", "").split(";"))if(!sql.isBlank())try(var s=c.createStatement()){s.execute(sql);}}
 static int count(Connection c,String sql)throws Exception{try(var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getInt(1);}}
 public static void main(String[] args)throws Exception{try(var c=DriverManager.getConnection("jdbc:h2:mem:seed;MODE=MySQL","sa","")){
 String root="backend/src/main/resources/";apply(c,root+"schema.sql");apply(c,root+"data.sql");
 if(count(c,"SELECT COUNT(*) FROM role_permissions")!=5) throw new AssertionError("initial seed");
 try(var s=c.createStatement()){s.executeUpdate("DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code='CREATOR') AND permission_id=(SELECT id FROM permissions WHERE code='PROJECT_WRITE')");}
 apply(c,root+"schema.sql");apply(c,root+"data.sql");
 if(count(c,"SELECT COUNT(*) FROM role_permissions")!=4)throw new AssertionError("permission restored on restart");
 System.out.println("H2: schema, default permission seed and restart persistence PASS");
 }}
}
