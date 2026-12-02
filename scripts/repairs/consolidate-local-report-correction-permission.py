"""Consolidate the two identified int_main menu records in the local database only.

Run without --apply to verify the entire transaction and roll it back.
The subsequent formal correction-permission migration grants any new access.
"""
import argparse
import json
import os

import pymysql

OLD, KEEP = 605071328, 2026113002
PERM = 'mes:pro-process-pool:event-revision:update'
ACTOR = 'local-revision-menu-merge'


def repair(db, apply):
    with db.cursor() as c:
        def rows(sql, args=()):
            c.execute(sql, args)
            return list(c.fetchall())

        def require(ok, message):
            if not ok:
                raise ValueError(message)

        c.execute('SET TRANSACTION ISOLATION LEVEL SERIALIZABLE')
        db.begin()
        menus = rows('SELECT m.id,m.parent_id,p.component,m.type,m.status,m.deleted+0 FROM system_menu m '
                     'JOIN system_menu p ON p.id=m.parent_id WHERE m.permission=%s ORDER BY m.id FOR UPDATE', (PERM,))
        require(len(menus)==2 and menus[0][:2]==(OLD,5700) and menus[1][:3]==
                (KEEP,900435,'mes/pro/processpool/PqcLeaderWorkbenchPage') and
                all(m[3:]==(3,0,0) for m in menus), 'Unexpected permission identity')
        require(not rows('SELECT id FROM system_menu WHERE parent_id=%s AND deleted=0',(OLD,)), 'Old node has children')
        require(not rows('SELECT menu_id FROM system_entitlement_grant WHERE menu_id IN (%s,%s)',(OLD,KEEP)),
                'Explicit entitlement references require separate review')
        def links():
            return rows('SELECT id,tenant_id,role_id,menu_id FROM system_role_menu '
                        'WHERE menu_id IN (%s,%s) AND deleted=0 ORDER BY id FOR UPDATE',(OLD,KEEP))
        existing = links()
        keep_roles = {(t,r) for _,t,r,m in existing if m==KEEP}
        expected = {(t,r) for _,t,r,m in existing}
        require(len(existing)==len({(t,r,m) for _,t,r,m in existing}), 'Duplicate active role-menu link')
        changed_tenants = set()
        old_links = overlap = 0
        for ident,t,r,m in existing:
            if m!=OLD:
                continue
            old_links += 1
            changed_tenants.add(t)
            if (t,r) in keep_roles:
                overlap += 1
                c.execute('UPDATE system_role_menu SET deleted=1,updater=%s,update_time=NOW() WHERE id=%s',(ACTOR,ident))
            else:
                c.execute('UPDATE system_role_menu SET menu_id=%s,updater=%s,update_time=NOW() WHERE id=%s',(KEEP,ACTOR,ident))
        changed_packages = 0
        for ident,raw in rows('SELECT id,menu_ids FROM system_tenant_package WHERE deleted=0 FOR UPDATE'):
            ids=json.loads(raw)
            require(isinstance(ids,list) and str(OLD) not in ids and str(KEEP) not in ids,'Invalid package scope')
            if OLD not in ids:
                continue
            require(ids.count(OLD)==1 and ids.count(KEEP)<=1,'Duplicate package menu IDs')
            updated=[KEEP if x==OLD else x for x in ids if x!=OLD or KEEP not in ids]
            c.execute('UPDATE system_tenant_package SET menu_ids=%s,updater=%s,update_time=NOW() WHERE id=%s',
                      (json.dumps(updated),ACTOR,ident))
            require(json.loads(rows('SELECT menu_ids FROM system_tenant_package WHERE id=%s',(ident,))[0][0])==updated,
                    'Package mismatch')
            changed_tenants.update(t for t, in rows('SELECT id FROM system_tenant WHERE package_id=%s AND deleted=0',(ident,)))
            changed_packages+=1
        final=links()
        require(all(m==KEEP for _,t,r,m in final) and len(final)==len(expected) and
                {(t,r) for _,t,r,m in final}==expected,'Effective role grants changed')
        for tenant in sorted(changed_tenants):
            c.execute('UPDATE system_approval_authority_revision SET revision=revision+1,updated_at=NOW() WHERE tenant_id=%s',(tenant,))
            require(c.rowcount==1,'Missing authority revision for affected tenant')
        c.execute("UPDATE system_menu SET permission='',status=1,deleted=1,updater=%s,update_time=NOW() WHERE id=%s",(ACTOR,OLD))
        require(rows('SELECT id FROM system_menu WHERE permission=%s',(PERM,))==[(KEEP,)],'Permission not unique')
        if apply:
            db.commit()
        else:
            db.rollback()
        print(json.dumps(dict(committed=apply,oldLinks=old_links,overlap=overlap,rolesPreserved=len(expected),
                              packagesChanged=changed_packages,affectedTenants=len(changed_tenants))))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apply',action='store_true')
    args=parser.parse_args()
    with pymysql.connect(host='127.0.0.2',port=23306,user='root',database='ruoyi-vue-pro',
                         password=os.environ['INTRUOYI_LOCAL_MYSQL_PASSWORD'],charset='utf8mb4') as db:
        repair(db,args.apply)
