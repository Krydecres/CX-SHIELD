import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'privacy_api.dart';

class PrivacyRetentionPage extends StatefulWidget {
  const PrivacyRetentionPage({super.key, required this.session, this.api});
  final SessionController session;
  final PrivacyApi? api;
  @override
  State<PrivacyRetentionPage> createState() => _PrivacyRetentionPageState();
}

class _PrivacyRetentionPageState extends State<PrivacyRetentionPage> {
  late final PrivacyApi _api = widget.api ?? PrivacyApi(widget.session.api);
  bool _loading = true, _busy = false;
  String? _error, _notice;
  Map<String, dynamic> _settings = {};
  List<Map<String, dynamic>> _policies = [], _requests = [], _customers = [];
  Map<String, dynamic>? _preview;
  String? get _businessId => widget.session.me?.memberships.isNotEmpty == true ? widget.session.me!.memberships.first.business.id : null;
  @override
  void initState() { super.initState(); widget.session.addListener(_reload); _load(); }
  @override
  void dispose() { widget.session.removeListener(_reload); super.dispose(); }
  void _reload() { if (mounted) _load(); }
  Future<void> _load() async {
    final id = _businessId;
    if (id == null || id.isEmpty) { setState(() { _loading=false; _error='Chưa chọn doanh nghiệp.'; }); return; }
    setState(() { _loading=true; _error=null; });
    try {
      final values = await Future.wait([_api.settings(id), _api.policies(id), _api.requests(id), _api.customers(id)]);
      if (!mounted) return;
      setState(() { _settings=values[0] as Map<String,dynamic>; _policies=values[1] as List<Map<String,dynamic>>; _requests=values[2] as List<Map<String,dynamic>>; _customers=values[3] as List<Map<String,dynamic>>; _loading=false; });
    } on ApiException catch (e) { if (mounted) setState(() { _error=e.message; _loading=false; }); }
    catch (e) { if (mounted) setState(() { _error='Không tải được cài đặt quyền riêng tư: $e'; _loading=false; }); }
  }
  Future<void> _savePolicy(String type, String action, int days, bool enabled) async {
    final id=_businessId; if(id==null) return;
    setState(() => _busy=true);
    try { await _api.savePolicy(id, {'dataType':type,'action':action,'afterDays':days,'enabled':enabled}); await _load(); }
    on ApiException catch(e) { if(mounted) setState(() => _error=e.message); }
    finally { if(mounted) setState(() => _busy=false); }
  }
  Future<void> _saveSettings({bool? auto, bool? consent, bool? requireConsent}) async {
    final id=_businessId; if(id==null) return;
    final v={'auto_retention_enabled':auto??(_settings['auto_retention_enabled'] as bool? ?? false),'show_consent':consent??(_settings['show_consent'] as bool? ?? true),'require_consent':requireConsent??(_settings['require_consent'] as bool? ?? false),'policy_url':_settings['policy_url']};
    setState(()=>_busy=true);
    try { _settings=await _api.saveSettings(id,v); if(mounted)setState(()=>_notice='Đã lưu cài đặt.'); }
    on ApiException catch(e) { if(mounted)setState(()=>_error=e.message); }
    finally { if(mounted)setState(()=>_busy=false); }
  }
  Future<void> _previewRun() async { final id=_businessId;if(id==null)return; setState(()=>_busy=true);try{_preview=await _api.preview(id);if(mounted)setState(()=>_notice='Đã tạo bản xem trước; không có dữ liệu nào bị thay đổi.');}on ApiException catch(e){if(mounted)setState(()=>_error=e.message);}finally{if(mounted)setState(()=>_busy=false);} }
  Future<void> _newRequest() async {
    final id=_businessId;if(id==null)return;
    if(_customers.isEmpty){setState(()=>_error='Doanh nghiệp chưa có khách hàng để gắn với yêu cầu.');return;}
    final selection=await showDialog<(String,String)>(context:context,builder:(ctx)=>AlertDialog(title:const Text('Tạo yêu cầu dữ liệu'),content:SizedBox(width:460,height:420,child:ListView(children:[for(final c in _customers) ListTile(title:Text('${c['name']??'Khách hàng'}'),subtitle:Text('${c['phone']??'Không có số điện thoại'}'),onTap:()=>showDialog<String>(context:ctx,builder:(typeCtx)=>SimpleDialog(title:const Text('Chọn loại yêu cầu'),children:[for(final t in ['ACCESS','RECTIFY','ERASE','RESTRICT','EXPORT']) SimpleDialogOption(onPressed:()=>Navigator.pop(typeCtx,t),child:Text(_requestLabel(t)))])).then((type){if(type!=null)Navigator.pop(ctx,(type,c['id'].toString()));}))]))));
    if(selection==null)return;setState(()=>_busy=true);try{await _api.createRequest(id,selection.$1,selection.$2);await _load();}on ApiException catch(e){if(mounted)setState(()=>_error=e.message);}finally{if(mounted)setState(()=>_busy=false);}
  }
  @override
  Widget build(BuildContext context) {
    return AdminPage(title:'Quyền riêng tư dữ liệu',subtitle:'D5-15 · Thiết lập đồng thuận, thời hạn lưu trữ và xử lý yêu cầu dữ liệu cá nhân.',actions:FilledButton.tonalIcon(onPressed:_busy?null:_previewRun,icon:const Icon(Icons.preview_outlined),label:const Text('Xem trước tác vụ')),children:[
      if(_error!=null) NoticeBanner(message:_error!, type:NoticeType.error), if(_notice!=null) NoticeBanner(message:_notice!, type:NoticeType.success),
      if(_loading) const Center(child:CircularProgressIndicator()) else ...[
        Card(child:Padding(padding:const EdgeInsets.all(20),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[Text('Thiết lập đồng thuận',style:Theme.of(context).textTheme.titleMedium),SwitchListTile(contentPadding:EdgeInsets.zero,title:const Text('Hiển thị thông báo đồng thuận'),value:_settings['show_consent'] as bool? ?? true,onChanged:(v)=>_saveSettings(consent:v)),SwitchListTile(contentPadding:EdgeInsets.zero,title:const Text('Bắt buộc đồng thuận trước khi gửi khảo sát'),value:_settings['require_consent'] as bool? ?? false,onChanged:(v)=>_saveSettings(requireConsent:v)),SwitchListTile(contentPadding:EdgeInsets.zero,title:const Text('Cho phép tác vụ lưu trữ tự động'),subtitle:const Text('Mặc định tắt. Tác vụ hiện chỉ hỗ trợ xem trước, không tự xóa dữ liệu.'),value:_settings['auto_retention_enabled'] as bool? ?? false,onChanged:(v)=>_saveSettings(auto:v))]))),
        const SizedBox(height:16),Card(child:Padding(padding:const EdgeInsets.all(20),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[Text('Chính sách lưu trữ',style:Theme.of(context).textTheme.titleMedium),const SizedBox(height:8),for(final type in ['CUSTOMER_PROFILE','FEEDBACK','SURVEY_SESSION','SURVEY_ANSWER','NPS_RESPONSE','POS_TRANSACTION']) _PolicyTile(type:type,policy:_policies.where((p)=>p['data_type']==type).firstOrNull,busy:_busy,onSave:_savePolicy)]))),
        const SizedBox(height:16),Card(child:Padding(padding:const EdgeInsets.all(20),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[Row(children:[Expanded(child:Text('Yêu cầu dữ liệu cá nhân',style:Theme.of(context).textTheme.titleMedium)),TextButton.icon(onPressed:_busy?null:_newRequest,icon:const Icon(Icons.add),label:const Text('Thêm yêu cầu'))]),if(_requests.isEmpty) const Text('Chưa có yêu cầu.') else for(final r in _requests) ListTile(title:Text('${r['code']} · ${_requestLabel(r['type']?.toString())}'),subtitle:Text('Tiếp nhận: ${_formatDate(r['received_at'])}${r['due_at']==null?'':' · Hạn xử lý: ${_formatDate(r['due_at'])}'}'),trailing:DropdownButton<String>(value:(r['status'] as String?)??'RECEIVED',items:const [DropdownMenuItem(value:'RECEIVED',child:Text('Tiếp nhận')),DropdownMenuItem(value:'IN_PROGRESS',child:Text('Đang xử lý')),DropdownMenuItem(value:'COMPLETED',child:Text('Hoàn tất')),DropdownMenuItem(value:'REJECTED',child:Text('Từ chối'))],onChanged:(v)async{if(v==null)return;final id=_businessId;if(id==null)return;if(v=='COMPLETED'&&r['type']=='ERASE'){final confirm=await showDialog<bool>(context:context,builder:(ctx)=>AlertDialog(title:const Text('Ẩn danh hóa dữ liệu khách?'),content:const Text('Hoàn tất yêu cầu ERASE sẽ gỡ tên, số điện thoại, email và các liên kết định danh khỏi những bảng liên quan. Các bản ghi thống kê được giữ lại.'),actions:[TextButton(onPressed:()=>Navigator.pop(ctx,false),child:const Text('Hủy')),FilledButton(onPressed:()=>Navigator.pop(ctx,true),child:const Text('Ẩn danh hóa'))]));if(confirm!=true)return;}setState(()=>_busy=true);try{await _api.updateRequest(id,r['id'].toString(),v);await _load();}on ApiException catch(e){if(mounted)setState(()=>_error=e.message);}finally{if(mounted)setState(()=>_busy=false);}}))]))),
        if(_preview!=null) Card(child:ListTile(leading:const Icon(Icons.fact_check_outlined),title:Text('Bản xem trước: ${_preview!['eligibleCount']} hồ sơ phù hợp'),subtitle:Text(_preview!['message']?.toString()??''))),
      ],
    ]);
  }
}

class _PolicyTile extends StatefulWidget {
  const _PolicyTile({required this.type,required this.policy,required this.busy,required this.onSave});
  final String type; final Map<String,dynamic>? policy; final bool busy; final Future<void> Function(String,String,int,bool) onSave;
  @override State<_PolicyTile> createState()=>_PolicyTileState();
}
class _PolicyTileState extends State<_PolicyTile> {
  late final TextEditingController _days=TextEditingController(text:(widget.policy?['after_days']??365).toString());
  @override void dispose(){_days.dispose();super.dispose();}
  @override Widget build(BuildContext context){final enabled=widget.policy?['enabled'] as bool? ?? false;final action=widget.policy?['action'] as String? ?? 'ANONYMIZE';return Padding(padding:const EdgeInsets.symmetric(vertical:6),child:Wrap(crossAxisAlignment:WrapCrossAlignment.center,spacing:12,runSpacing:8,children:[SizedBox(width:180,child:Text(_dataTypeLabel(widget.type))),SizedBox(width:140,child:DropdownButtonFormField<String>(isExpanded:true,value:action,items:const [DropdownMenuItem(value:'ANONYMIZE',child:Text('Ẩn danh')),DropdownMenuItem(value:'DELETE',child:Text('Xóa'))],onChanged:(v){if(v!=null)widget.onSave(widget.type,v,int.tryParse(_days.text)??365,enabled);},decoration:const InputDecoration(labelText:'Hành động'))),SizedBox(width:110,child:TextField(controller:_days,keyboardType:TextInputType.number,decoration:const InputDecoration(labelText:'Số ngày'))),Switch(value:enabled,onChanged:(v)=>widget.onSave(widget.type,action,int.tryParse(_days.text)??365,v)),IconButton(onPressed:widget.busy?null:()=>widget.onSave(widget.type,action,int.tryParse(_days.text)??365,enabled),icon:const Icon(Icons.save_outlined),tooltip:'Lưu chính sách')]));}
}

String _requestLabel(String? type) => switch (type) {
      'ACCESS' => 'Xem dữ liệu',
      'RECTIFY' => 'Sửa dữ liệu',
      'ERASE' => 'Xoá (ẩn danh) dữ liệu',
      'RESTRICT' => 'Hạn chế xử lý',
      'EXPORT' => 'Xuất dữ liệu',
      _ => type ?? '—',
    };

String _dataTypeLabel(String type) => switch (type) {
      'CUSTOMER_PROFILE' => 'Hồ sơ khách hàng',
      'FEEDBACK' => 'Góp ý',
      'SURVEY_SESSION' => 'Lượt khảo sát',
      'SURVEY_ANSWER' => 'Câu trả lời khảo sát',
      'NPS_RESPONSE' => 'Phản hồi NPS',
      'POS_TRANSACTION' => 'Hoá đơn POS',
      _ => type,
    };

String _formatDate(dynamic value) {
  final date = value is String ? DateTime.tryParse(value)?.toLocal() : null;
  if (date == null) return '—';
  String two(int number) => number.toString().padLeft(2, '0');
  return '${two(date.day)}/${two(date.month)}/${date.year}';
}
